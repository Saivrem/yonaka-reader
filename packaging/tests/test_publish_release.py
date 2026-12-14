import unittest

if __package__:
    from .release_support import ReleaseChecks
else:
    from release_support import ReleaseChecks


class ReleaseTest(ReleaseChecks, unittest.TestCase):
    def test_manifest_covers_all_six_packages(self):
        with self.scenario("complete packages", {}):
            self.assertEqual(self.assets, self.prepare())
            self.assert_assets()
            self.assert_requests()

    def test_rejects_missing_empty_duplicate_and_wrong_version(self):
        for name, case in self.cases["invalid-packages"].items():
            with self.scenario(name, case):
                self.assert_rejected(self.prepare)
                self.assert_requests()

    def test_published_version_is_untouched(self):
        with self.scenario("published", self.cases["existing-releases"]["already published"]):
            self.publish()
            self.assert_requests("list")
            self.assert_no_output()

    def test_conflicting_draft_is_rejected(self):
        with self.scenario("conflicting draft", self.cases["existing-releases"]["conflicting draft"]):
            self.assert_rejected(self.publish)
            self.assert_requests("list")
            self.assert_no_output()

    def test_conflicting_tag_is_rejected(self):
        with self.scenario("conflicting tag", self.cases["tags"]["conflicting"]):
            self.assert_rejected(self.ensure_tag)
            self.assert_requests("lookup")

    def test_annotated_tag_is_resolved(self):
        with self.scenario("annotated tag", self.cases["tags"]["annotated"]):
            self.ensure_tag()
            self.assert_requests("lookup", "resolve")

    def test_missing_tag_targets_tested_commit(self):
        with self.scenario("missing tag", self.cases["tags"]["missing"]):
            self.ensure_tag()
            self.assert_requests("lookup", "tag")

    def test_invalid_version_or_commit_cannot_mutate_remote(self):
        for name, case in self.cases["invalid-targets"].items():
            with self.scenario(name, case):
                self.assert_rejected(self.publish)
                self.assert_requests()
                self.assert_no_output()

    def test_new_release_and_draft_retry_publish_only_after_verified_upload(self):
        for name, case in self.cases["successful"].items():
            with self.scenario(name, case):
                self.publish()
                self.assert_assets()
                self.assert_requests(*case["requests"])

    def test_incomplete_or_corrupt_upload_cannot_publish(self):
        draft = self.cases["failed-verification"]
        for name, case in self.cases["corrupt-uploads"].items():
            with self.scenario(name, {**draft, **case}):
                self.assert_rejected(self.publish)
                self.assert_assets()
                self.assert_requests(*draft["requests"])


if __name__ == "__main__":
    unittest.main()
