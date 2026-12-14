"""Exercise the release script with real files and a simulated gh process."""

from contextlib import contextmanager, redirect_stdout
import hashlib
import importlib.util
from io import StringIO
import json
import os
from pathlib import Path
import subprocess
import tempfile
from unittest.mock import call, patch


FIXTURES = Path(__file__).with_name("release")
SPEC = importlib.util.spec_from_file_location(
    "publish_release", Path(__file__).parents[1] / "tools" / "publish_release.py"
)
release = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(release)


def load(name):
    return json.loads((FIXTURES / f"{name}.json").read_text(encoding="utf-8"))


def response(body):
    if isinstance(body, dict) and "returncode" in body:
        return subprocess.CompletedProcess(["gh"], stdout="", **body)
    output = body if isinstance(body, str) else json.dumps(body)
    return subprocess.CompletedProcess(["gh"], 0, stdout=output, stderr="")


class ReleaseChecks:
    def setUp(self):
        self.cases = load("cases")
        self.maxDiff = None

    def scenario(self, name):
        return self._isolate(name, self.cases["individual"][name])

    def examples(self, group):
        defaults = self.cases["failed-verification"] if group == "corrupt-uploads" else {}
        for name, case in self.cases[group].items():
            yield self._isolate(name, {**defaults, **case})

    @contextmanager
    def _isolate(self, name, case):
        with self.subTest(case=name), tempfile.TemporaryDirectory() as root, \
                patch.object(release, "subprocess", spec_set=["run"]) as process:
            self.source = Path(root) / "input"
            self.source.mkdir()
            self.output = Path(root) / "output"
            self.target = self.cases["target"]
            self.version = case.get("version", self.target["version"])
            self.commit = case.get("commit", self.target["commit"])
            self.error = case.get("error")
            self.message = case.get("message")
            self._write_packages(case.get("files", {}))
            self.runner = process.run
            self._simulate_github(case)
            self.expected_calls = self._requests(case.get("requests", []))
            yield

    def _write_packages(self, changes):
        packages = load("packages")
        packages.update(changes)
        for name, contents in packages.items():
            if contents is not None:
                (self.source / name).write_bytes(contents.encode("utf-8"))

    def _simulate_github(self, case):
        responses = load("responses")
        uploaded = responses["uploaded"][0]["assets"]
        if os.linesep == "\r\n":
            uploaded[-1] = load("windows-manifest")
        self.assets = [self.output / asset["name"] for asset in uploaded]
        self.metadata = [(asset["name"], asset["size"], asset["digest"]) for asset in uploaded]

        if "remove" in case:
            uploaded[:] = [asset for asset in uploaded if asset["name"] != case["remove"]]
        elif "extra" in case:
            uploaded.append(case["extra"])
        elif "change" in case:
            uploaded[0].update(case["change"])

        self.runner.side_effect = [response(responses[name]) for name in case.get("responses", [])]

    def prepare(self):
        return release.prepare_assets(self.source, self.output, self.version)

    def ensure_tag(self):
        release.ensure_tag(self.target["repository"], self.target["tag"], self.commit)

    def publish(self):
        with redirect_stdout(StringIO()) as output:
            release.publish(self.target["repository"], self.commit, self.version, self.source, self.output)
        self.assertEqual(self.message, output.getvalue().strip())

    def assert_rejected(self, action):
        with self.assertRaises(ValueError) as failure:
            action()
        self.assertEqual(self.error, str(failure.exception))

    def assert_assets(self):
        self.assertEqual(sorted(self.assets), sorted(self.output.iterdir()))
        actual = [
            (path.name, path.stat().st_size, "sha256:" + hashlib.sha256(path.read_bytes()).hexdigest())
            for path in self.assets
        ]
        self.assertEqual(self.metadata, actual)
        manifest = (FIXTURES / "SHA256SUMS").read_text(encoding="ascii")
        self.assertEqual(manifest, (self.output / "SHA256SUMS").read_text(encoding="ascii"))

    def _requests(self, names):
        requests = load("requests")
        expected = []
        for name in names:
            request = requests[name]
            args = request["args"].copy()
            if name == "upload":
                args.extend(map(str, self.assets))
            expected.append(call(args, input=request.get("payload"), text=True, capture_output=True))
        return expected

    def assert_requests(self):
        actual = []
        for invocation in self.runner.call_args_list:
            options = invocation.kwargs.copy()
            if options.get("input") is not None:
                options["input"] = json.loads(options["input"])
            actual.append(call(*invocation.args, **options))
        self.assertEqual(self.expected_calls, actual)

    def assert_no_output(self):
        self.assertFalse(self.output.exists())
