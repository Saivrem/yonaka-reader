using namespace System.Windows.Automation

param(
    [Parameter(Mandatory)][string] $Installer,
    [Parameter(Mandatory)][string] $Log
)

$ErrorActionPreference = 'Stop'
if ($env:GITHUB_ACTIONS -ne 'true' -or $env:RUNNER_ENVIRONMENT -ne 'github-hosted') {
    throw 'Run the MSI wizard test only on a disposable GitHub-hosted runner.'
}
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
$formats = (Get-Content -Raw "$PSScriptRoot/windows_handlers.json" | ConvertFrom-Json).PSObject.Properties.Name |
    ForEach-Object { $_.Substring(1).ToUpperInvariant() }

function Wait-Control([string] $name, [string] $state) {
    $deadline = [DateTime]::UtcNow.AddSeconds(15)
    do {
        if ($setup.HasExited) { throw "Setup exited with $($setup.ExitCode) before '$name'" }
        $windows = [AutomationElement]::RootElement.FindAll([TreeScope]::Children, $owner)
        $visible = [Collections.Generic.List[string]]::new()
        try {
            foreach ($window in $windows) {
                foreach ($control in $window.FindAll([TreeScope]::Descendants, [Condition]::TrueCondition)) {
                    $label = ([string]$control.Current.Name).Replace('&', '').Trim([char[]]' <>')
                    $visible.Add($label)
                    if ($label -ne $name -or -not $control.Current.IsEnabled) { continue }
                    if ($state -and $control.GetCurrentPattern([TogglePattern]::Pattern).Current.ToggleState -ne $state) {
                        continue
                    }
                    return $control
                }
            }
        } catch [ElementNotAvailableException] {
            # The previous page closed while UI Automation enumerated its controls.
        }
        Start-Sleep -Milliseconds 150
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Expected '$name' $state in setup. Found: $($visible -join ', ')"
}

function Invoke-SetupButton([string] $name) {
    Write-Host "Clicking $name"
    (Wait-Control $name).GetCurrentPattern([InvokePattern]::Pattern).Invoke()
}

function Assert-Selection([string[]] $expected) {
    foreach ($format in $formats) {
        $state = if ($expected -contains $format) { 'On' } else { 'Off' }
        $null = Wait-Control $format $state
    }
    Write-Host "Checked formats: [$expected]"
}

# Exercise the wizard in full UI mode. Cancel before installation or launching Settings.
$setup = Start-Process msiexec.exe -ArgumentList "/i ""$Installer"" /qf /l*v ""$Log""" -PassThru
try {
    Write-Host "Setup PID $($setup.Id)"
    $owner = [PropertyCondition]::new([AutomationElement]::ProcessIdProperty, $setup.Id)
    Invoke-SetupButton 'Next'
    $null = Wait-Control 'Back'
    Invoke-SetupButton 'Next'
    Assert-Selection @()
    Invoke-SetupButton 'Select all'
    Assert-Selection $formats
    Invoke-SetupButton 'Select all'
    Assert-Selection $formats
    (Wait-Control 'ZIP').GetCurrentPattern([TogglePattern]::Pattern).Toggle()
    $exceptZip = $formats | Where-Object { $_ -ne 'ZIP' }
    Assert-Selection $exceptZip
    Invoke-SetupButton 'Next'
    $null = Wait-Control 'Install'
    Invoke-SetupButton 'Back'
    Assert-Selection $exceptZip
    Invoke-SetupButton 'Select all'
    Assert-Selection $formats
    Invoke-SetupButton 'Cancel'
    Invoke-SetupButton 'Yes'
    Invoke-SetupButton 'Finish'
    if (-not $setup.WaitForExit(15000) -or $setup.ExitCode -ne 1602) {
        throw "Expected cancelled setup, got $($setup.ExitCode)"
    }
    Write-Host 'PASS: Select all, repeated selection, individual selection and back navigation'
} finally {
    if (-not $setup.HasExited) { $setup.Kill() }
    if (-not $setup.WaitForExit(5000)) { throw "Setup PID $($setup.Id) did not exit" }
    Write-Host "Setup PID $($setup.Id) exited"
    $setup.Dispose()
}
