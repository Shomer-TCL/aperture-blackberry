# SPDX-License-Identifier: Apache-2.0

"""Host-side guards for the QR scanner and the default Shomer Camera package."""

import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app" / "src" / "main"
CODE = APP / "java" / "com" / "shomer" / "camera"
LOG_CALL = re.compile(r"\bLog\s*\.\s*\w+\s*\(")
LITERAL_LOG = re.compile(r'\s*(?:"[^"\n$]*"|LOG_TAG)\s*,\s*"[^"\n$]*"\s*\)')
LENS_WIRING = re.compile(
    r"GoogleLens(?:Utils|Button)|google_lens|launcher[\s_-]*lens|lens_launcher"
    r"|com\.google\.android\.(?:apps\.googlecamera\.fishfood|googlequicksearchbox)",
    re.IGNORECASE,
)


class CameraReleaseBoundaries(unittest.TestCase):
    def assert_literal_qr_logs(self, source):
        # Only tag and fixed diagnostic text. No values, interpolation, or
        # Throwable arguments: a parser exception may expose its input too.
        for call in LOG_CALL.finditer(source):
            self.assertIsNotNone(
                LITERAL_LOG.match(source, call.end()),
                f"Non-literal QR diagnostic: {source[call.start():].splitlines()[0]}",
            )

    def test_qr_diagnostics_do_not_log_payloads_or_parse_exceptions(self):
        for file in sorted((CODE / "qr").glob("*.kt")):
            with self.subTest(source=file.name):
                self.assert_literal_qr_logs(file.read_text(encoding="utf-8"))

        activity = (CODE / "CameraActivity.kt").read_text(encoding="utf-8")
        chip_method = re.search(
            r"(?ms)^    private fun updateLiveQrChip\b.*?^    }\s*$", activity
        )
        self.assertIsNotNone(chip_method, "Check the current live QR UI method")
        self.assert_literal_qr_logs(chip_method.group())

    def test_google_lens_is_not_wired_into_default_camera(self):
        for file in [ROOT / "settings.gradle.kts", APP / "AndroidManifest.xml"]:
            self.assertNotRegex(file.read_text(encoding="utf-8"), LENS_WIRING)
        for folder, extensions in [(APP / "java", {".kt", ".java"}), (APP / "res", {".xml"})]:
            for file in folder.rglob("*"):
                if file.suffix in extensions:
                    with self.subTest(source=file.relative_to(ROOT)):
                        self.assertNotRegex(file.name, LENS_WIRING)
                        self.assertNotRegex(file.read_text(encoding="utf-8"), LENS_WIRING)

    def test_normal_camera_does_not_bind_or_decode_qr(self):
        activity = (CODE / "CameraActivity.kt").read_text(encoding="utf-8")
        binding = activity.split("private fun bindCameraUseCases(", 1)[1]
        photo = binding.split("is CameraConfiguration.Photo ->", 1)[1].split(
            "is CameraConfiguration.Video ->", 1)[0]
        video = binding.split("is CameraConfiguration.Video ->", 1)[1].split(
            "is CameraConfiguration.Qr ->", 1)[0]
        qr = binding.split("is CameraConfiguration.Qr ->", 1)[1].split(
            "// Get the camera selector", 1)[0]
        for lane in (photo, video):
            self.assertIn("clearImageAnalysisAnalyzer()", lane)
            self.assertIn("setDedicatedQrMode(false)", lane)
            self.assertNotIn("setImageAnalysisAnalyzer", lane)
            self.assertNotIn("CameraController.IMAGE_ANALYSIS", lane)
        self.assertIn("setImageAnalysisAnalyzer", qr)
        self.assertIn("CameraController.IMAGE_ANALYSIS", qr)
        self.assertIn("viewModel.cameraMode.value == CameraMode.QR", activity)
        analyzer = (CODE / "qr/QrImageAnalyzer.kt").read_text(encoding="utf-8")
        self.assertIn("if (!dedicatedQrMode", analyzer)
        self.assertIn("frameSession != session", analyzer)

    def test_native_qr_scanner_and_optical_lens_selector_remain(self):
        activity = (CODE / "CameraActivity.kt").read_text(encoding="utf-8")
        self.assertIn("viewModel.qrImageAnalyzer", activity)
        self.assertIn("lensSelectorLayout.onCameraChangeCallback", activity)
        self.assertIn("rawText = qrResult.text", activity)


if __name__ == "__main__":
    unittest.main()
