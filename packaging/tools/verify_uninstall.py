"""Real install/uninstall smoke test, restricted to disposable GitHub-hosted runners.

Never run this on a developer's workstation: it intentionally registers the app
with Windows Installer / APT and verifies removal of the installed files.
"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile
import uuid
import zipfile


def run(command, allowed=(0,), properties=None):
    print('Running:', ascii(' '.join(str(arg) for arg in command)), flush=True)
    arguments = [str(arg) for arg in command]
    if properties:
        # msiexec parses PROPERTY="value with spaces", not "PROPERTY=value with spaces".
        # Python's normal list quoting produces the latter and can open a modal help dialog.
        arguments = subprocess.list2cmdline(arguments)
        for name, value in properties.items():
            if not name.isupper() or not name.isidentifier() or '"' in str(value):
                raise ValueError('Invalid MSI property')
            arguments += f' {name}="{value}"'
    result = subprocess.run(arguments, check=False, timeout=300)
    if result.returncode not in allowed:
        raise RuntimeError(f'{command[0]} failed with exit code {result.returncode}')


def windows_registration():
    import winreg
    matches = []
    for hive in (winreg.HKEY_CURRENT_USER, winreg.HKEY_LOCAL_MACHINE):
        for view in (winreg.KEY_WOW64_64KEY, winreg.KEY_WOW64_32KEY):
            try:
                root = winreg.OpenKey(hive, r'Software\Microsoft\Windows\CurrentVersion\Uninstall',
                                      0, winreg.KEY_READ | view)
            except FileNotFoundError:
                continue
            with root:
                for index in range(winreg.QueryInfoKey(root)[0]):
                    name = winreg.EnumKey(root, index)
                    with winreg.OpenKey(root, name) as key:
                        try:
                            display = winreg.QueryValueEx(key, 'DisplayName')[0]
                            uninstall = winreg.QueryValueEx(key, 'UninstallString')[0]
                        except FileNotFoundError:
                            continue
                        if display == 'Yonaka Reader':
                            assert uninstall, 'Missing Windows uninstall command'
                            matches.append(name)
    return matches


def registry_values(root, path):
    import winreg
    try:
        with winreg.OpenKey(root, path) as key:
            entries = (winreg.EnumValue(key, i) for i in range(winreg.QueryInfoKey(key)[1]))
            return {name.casefold(): value for name, value, _ in entries}
    except FileNotFoundError:
        return {}


def windows_defaults(extensions):
    import winreg
    explorer = r'Software\Microsoft\Windows\CurrentVersion\Explorer\FileExts'
    return {ext: (registry_values(winreg.HKEY_CLASSES_ROOT, ext).get(''),
                  registry_values(winreg.HKEY_CURRENT_USER, fr'{explorer}\{ext}\UserChoice').get('progid'))
            for ext in extensions}


def verify_handlers(handlers, launcher, selected):
    import winreg
    user = winreg.HKEY_CURRENT_USER
    for ext, progid in handlers.items():
        choices = registry_values(user, fr'Software\Classes\{ext}\OpenWithProgids')
        command = registry_values(user, fr'Software\Classes\{progid}\shell\open\command').get('')
        if launcher:
            assert progid in choices, (ext, choices)
            assert command == f'"{launcher}" "%1"', (ext, command)
        else:
            assert progid not in choices and command is None, f'Handler left behind for {ext}'

    capabilities = r'Software\Dustyroom\Yonaka Reader\Capabilities'
    registered = registry_values(user, r'Software\RegisteredApplications').get('yonaka reader')
    assert registered == (capabilities if selected else None), registered
    actual = registry_values(user, capabilities + r'\FileAssociations')
    assert actual == {ext: handlers[ext] for ext in selected}, actual


def open_zip(launcher, output, book):
    with tempfile.TemporaryDirectory(dir=output) as profile:
        run(['pwsh', '-NoProfile', '-File', 'packaging/tests/windows_open.ps1',
             '-Launcher', launcher, '-WorkDir', profile, '-BookName', book])


def verify_windows(output):
    installer, = (output / 'msi').glob('*.msi')
    portable, = (output / 'portable').glob('*.zip')
    handlers = json.loads(Path('packaging/tests/windows_handlers.json').read_text(encoding='utf-8'))
    assert not windows_registration(), 'Refusing to replace an existing installation'
    target = output / 'installed app'
    assert not target.exists(), 'Installation target must be new'
    launcher = target / 'Yonaka Reader.exe'
    defaults = windows_defaults(handlers)
    run(['powershell.exe', '-NoProfile', '-File', 'packaging/tests/windows_setup.ps1',
         '-Installer', installer, '-Log', output / 'msi-wizard.log'])
    assert not windows_registration() and windows_defaults(handlers) == defaults, 'Cancel changed the system'
    for scenario, selected in [('silent', ()), ('custom', ('.cbz', '.pdf')), ('all', tuple(handlers))]:
        properties = {'INSTALLDIR': target}
        properties.update({'READER_' + ext[1:].upper(): '1' for ext in selected})
        try:
            run(['msiexec.exe', '/i', installer, '/qn', '/norestart',
                 '/l*v', output / f'msi-{scenario}-install.log'], allowed=(0, 3010), properties=properties)
            assert windows_registration(), 'Application not registered for Windows uninstall'
            assert launcher.is_file(), 'Installed launcher missing'
            assert (target / 'runtime/bin/java.exe').is_file(), 'Installed runtime missing'
            assert windows_defaults(handlers) == defaults, f'{scenario} installation changed default apps'
            verify_handlers(handlers, launcher, selected)
            if not selected:
                open_zip(launcher, output, '日本語.zip')
                open_zip(launcher, output, '123.zip')
        finally:
            if windows_registration():
                run(['msiexec.exe', '/x', installer, '/qn', '/norestart',
                     '/l*v', output / f'msi-{scenario}-uninstall.log'], allowed=(0, 3010))
        assert not windows_registration(), 'Uninstall registration left behind'
        assert not any(p.is_file() for p in target.rglob('*')), 'Installed files left behind'
        assert windows_defaults(handlers) == defaults, 'Uninstall changed default apps'
        verify_handlers(handlers, None, ())

    with tempfile.TemporaryDirectory(dir=output) as folder:
        with zipfile.ZipFile(portable) as archive:
            archive.extractall(folder)
        open_zip(Path(folder) / 'Yonaka Reader/Yonaka Reader.exe', output, '日本語/本 01.zip')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('platform', choices=['windows', 'linux'])
    args = parser.parse_args()
    if os.environ.get('GITHUB_ACTIONS') != 'true' or os.environ.get('RUNNER_ENVIRONMENT') != 'github-hosted':
        raise SystemExit('This test is only allowed on a disposable GitHub-hosted runner.')
    output = Path('build/desktop-packages').resolve() / args.platform
    unique = 'yonaka-uninstall-test-' + uuid.uuid4().hex
    book = output / (unique + '.txt')
    data_root = (Path(os.environ['APPDATA']) / 'YonakaReader' if args.platform == 'windows'
                 else Path(os.environ.get('XDG_DATA_HOME') or str(Path.home() / '.local/share')) / 'manga-reader')
    data_root.mkdir(parents=True, exist_ok=True)
    state = data_root / (unique + '.txt')
    for path in (book, state):
        with path.open('x') as stream:
            stream.write(unique)
    try:
        if args.platform == 'windows':
            verify_windows(output)
        else:
            installer, = (output / 'deb').glob('*.deb')
            name = subprocess.check_output(['dpkg-deb', '--field', str(installer), 'Package'], text=True).strip()
            assert name == 'yonaka-reader', name
            status = subprocess.run(['dpkg-query', '-W', '-f=${Status}', name], capture_output=True, text=True)
            assert 'install ok installed' not in status.stdout, 'Refusing to replace an existing installation'
            installed_files = []
            try:
                run(['sudo', 'apt-get', 'install', '-y', str(installer)])
                paths = subprocess.check_output(['dpkg-query', '-L', name], text=True).splitlines()
                installed_files = [Path(p) for p in paths if Path(p).is_file() or Path(p).is_symlink()]
                assert any(p.name == 'Yonaka Reader' for p in installed_files), 'Installed launcher missing'
                assert any(p.suffix == '.desktop' for p in installed_files), 'Desktop entry missing'
            finally:
                run(['sudo', 'apt-get', 'remove', '-y', name])
            status = subprocess.run(['dpkg-query', '-W', '-f=${Status}', name], capture_output=True, text=True)
            assert 'install ok installed' not in status.stdout, 'Package still installed'
            assert not any(p.exists() or p.is_symlink() for p in installed_files), 'Installed files left behind'
        for path in (book, state):
            assert path.read_text() == unique, 'Uninstall modified user books or reader data'
        print('PASS: real install/uninstall; binaries removed, user data and books retained')
    finally:
        # Only remove the uniquely named sentinels created by this run.
        book.unlink(missing_ok=True)
        state.unlink(missing_ok=True)


if __name__ == '__main__':
    main()
