import unittest

if __package__:
    from .release_support import ReleaseChecks
else:
    from release_support import ReleaseChecks


class ReleaseTest(ReleaseChecks, unittest.TestCase):
    def test_manifest_covers_all_six_packages(self):
        with self.scenario("complete packages"):
            self.assertEqual(self.assets, self.prepare())
            self.assert_assets()
            self.assert_requests()

    def test_rejects_missing_empty_duplicate_and_wrong_version(self):
        for example in self.examples("invalid-packages"):
            with example:
                self.assert_rejected(self.prepare)
                self.assert_requests()

    def test_published_version_is_untouched(self):
        with self.scenario("already published"):
            self.publish()
            self.assert_requests()
            self.assert_no_output()

    def test_conflicting_draft_is_rejected(self):
        with self.scenario("conflicting draft"):
            self.assert_rejected(self.publish)
            self.assert_requests()
            self.assert_no_output()

    def test_conflicting_tag_is_rejected(self):
        with self.scenario("conflicting tag"):
            self.assert_rejected(self.ensure_tag)
            self.assert_requests()

    def test_annotated_tag_is_resolved(self):
        with self.scenario("annotated tag"):
            self.ensure_tag()
            self.assert_requests()

    def test_missing_tag_targets_tested_commit(self):
        with self.scenario("missing tag"):
            self.ensure_tag()
            self.assert_requests()

    def test_invalid_version_or_commit_cannot_mutate_remote(self):
        for example in self.examples("invalid-targets"):
            with example:
                self.assert_rejected(self.publish)
                self.assert_requests()
                self.assert_no_output()

    def test_new_release_and_draft_retry_publish_only_after_verified_upload(self):
        for example in self.examples("successful"):
            with example:
                self.publish()
                self.assert_assets()
                self.assert_requests()

    def test_incomplete_or_corrupt_upload_cannot_publish(self):
        for example in self.examples("corrupt-uploads"):
            with example:
                self.assert_rejected(self.publish)
                self.assert_assets()
                self.assert_requests()


if __name__ == "__main__":
    unittest.main()
