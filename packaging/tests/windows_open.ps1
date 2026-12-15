param(
    [Parameter(Mandatory)][string] $Launcher,
    [Parameter(Mandatory)][string] $WorkDir,
    [Parameter(Mandatory)][string] $BookName
)

$ErrorActionPreference = 'Stop'
$info = [Diagnostics.FileVersionInfo]::GetVersionInfo($Launcher)
if ($info.FileDescription -cne 'Yonaka Reader' -or $info.ProductName -cne 'Yonaka Reader') {
    throw "Unexpected Windows name: '$($info.FileDescription)' / '$($info.ProductName)'"
}

$book = Join-Path $WorkDir $BookName
[void] [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($book))
Compress-Archive -LiteralPath 'src/test/resources/motion/grid.png' -DestinationPath $book
$expected = [IO.Path]::GetFileName($book) + ' - grid.png'

$start = [Diagnostics.ProcessStartInfo]::new($Launcher)
$start.UseShellExecute = $false
$start.Environment['APPDATA'] = $WorkDir
$start.ArgumentList.Add($book)
$root = [Diagnostics.Process]::Start($start)
$processes = @($root)
try {
    Write-Host "Opening $book with $Launcher (PID $($root.Id))"
    $deadline = [DateTime]::UtcNow.AddSeconds(45)
    do {
        if ($root.HasExited) {
            throw "Reader exited before displaying '$expected' (exit $($root.ExitCode))"
        }
        # jpackage can restart its own EXE with an updated PATH before starting the JVM.
        if ($processes.Count -eq 1) {
            foreach ($child in Get-Process -Name $root.ProcessName) {
                if ($child.Parent.Id -eq $root.Id) {
                    $processes += $child
                    Write-Host "Reader child PID $($child.Id)"
                }
            }
        }
        foreach ($app in $processes) {
            $app.Refresh()
            $title = $app.MainWindowTitle
            if ([string]::Equals($title, $expected, [StringComparison]::Ordinal)) {
                if (-not $app.CloseMainWindow() -or -not $root.WaitForExit(15000) -or $root.ExitCode -ne 0) {
                    throw "Reader did not exit cleanly after displaying '$title'"
                }
                Write-Host "PASS: Reader displayed '$title'"
                return
            }
        }
        Start-Sleep -Milliseconds 200
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Expected '$expected', last window title was '$title'"
} finally {
    foreach ($app in $processes) {
        if (-not $app.HasExited) {
            $app.Kill($true)
        }
        if (-not $app.WaitForExit(5000)) {
            throw "Reader PID $($app.Id) did not exit"
        }
        Write-Host "Reader PID $($app.Id) exited"
        $app.Dispose()
    }
}
