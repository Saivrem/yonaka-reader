param(
    [Parameter(Mandatory)] [string] $Launcher,
    [Parameter(Mandatory)] [string] $WorkDir
)

$ErrorActionPreference = 'Stop'
$mt = Get-Command mt.exe -CommandType Application -ErrorAction SilentlyContinue |
    Select-Object -First 1 -ExpandProperty Source
if (!$mt) {
    $kits = Get-ItemPropertyValue 'HKLM:\SOFTWARE\Microsoft\Windows Kits\Installed Roots' -Name KitsRoot10
    $mt = Get-Item (Join-Path $kits 'bin\10.*\x64\mt.exe') |
        Sort-Object { [version] $_.Directory.Parent.Name } -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (!$mt) { throw 'Install mt.exe from the Windows SDK to package the Reader launcher.' }

function Invoke-ManifestTool {
    & $mt -nologo @args
    if ($LASTEXITCODE -ne 0) { throw "mt.exe failed with exit code $LASTEXITCODE" }
}

# jpackage converts launch arguments through the process code page before Java sees them.
$path = Join-Path $WorkDir 'launcher.manifest'
Invoke-ManifestTool "-inputresource:$Launcher;#1" "-out:$path"
$manifest = [xml]::new()
$manifest.Load($path)
$settings = $manifest.GetElementsByTagName('windowsSettings', 'urn:schemas-microsoft-com:asm.v3')[0]
if (!$settings) { throw 'Missing windowsSettings in the jpackage launcher manifest.' }
$dpi = $settings.GetElementsByTagName('dpiAwareness', '*')[0].InnerText

$namespace = 'http://schemas.microsoft.com/SMI/2019/WindowsSettings'
$codePage = $settings.GetElementsByTagName('activeCodePage', $namespace)[0]
if (!$codePage) {
    $codePage = $settings.AppendChild($manifest.CreateElement('activeCodePage', $namespace))
}
$codePage.InnerText = 'UTF-8'
$manifest.Save($path)

# jpackage can mark the finished launcher read-only.
$file = Get-Item -LiteralPath $Launcher
$readOnly = $file.IsReadOnly
try {
    $file.IsReadOnly = $false
    Invoke-ManifestTool -manifest $path "-outputresource:$Launcher;#1"
} finally {
    $file.IsReadOnly = $readOnly
}

# Verify the embedded resource, including jpackage's existing high-DPI support.
Invoke-ManifestTool "-inputresource:$Launcher;#1" "-out:$path"
$manifest.Load($path)
if ($manifest.GetElementsByTagName('activeCodePage', $namespace)[0].InnerText -ne 'UTF-8' -or
    $manifest.GetElementsByTagName('dpiAwareness', '*')[0].InnerText -ne $dpi) {
    throw 'The launcher manifest did not retain its UTF-8 and DPI settings.'
}
