#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-MITNC-1.1
# Copyright (c) 2026 AsukaYaka
"""Select Android host regression suites and reject missing or empty reports."""
import os
from pathlib import Path
import subprocess
from xml.etree import ElementTree

SUITES = {
    "utils/io": ["AtomicMoveTest", "PathMoveTest"],
    "utils/ktor-client": ["SecureServicesTest", "LocalNetworkGateTest", "LegacyWebViewTrustTest"],
    "app/shared/app-platform": ["PhoneFormFactorTest"],
    "app/shared/ui-foundation": ["LanHttpResponseTest"],
    "app/shared/app-data": [
        "MediaSelectorAutoSelectUseCaseTest", "VideoResolverSettingsTest",
        "RepoFileUpdatesTest", "SettingsBackupTest", "SubjectRefetchTest", "TvCastSourceTest",
        "TvDownloadsTest", "TvDownloadSelectionTest", "MediaSelectorTvDownloadTest",
        "RepoHostedListTest", "MediaFetcherTest", "PlaybackFailureRecoveryTest", "JsonUserDataFileTest",
        "UpdateChannelsTest", "DataStoreJsonReaderTest", "DandanplayCredentialsTest", "SealedAppConfigTest",
        "DanmakuExtraSourcesTest", "MediaSourceSubscriptionUpdaterTest", "BundledSubscriptionsTest",
        "SubscriptionUpdateDataTest", "MediaSourceImporterParseTest", "MediaSourceSubscriptionDiffTest",
        "MediaSourceSubscriptionTagsTest", "SubscriptionKeepsUserChangesTest", "SubscriptionSyncTest",
        "TvRemoteNoticesTest", "TvRemotePlayerTest", "SiteLoginTest", "RuleMediaSourceLoginRequiredTest",
        "RuleEngineTest", "AniBakaRuleImporterTest", "AniBakaSubscriptionTest", "JsonApiMediaSourceEngineTest",
        "ChineseSimplifierTest", "GitHubDownloadMirrorsTest", "TvPairingBookTest",
        "TvSyncLoginTest", "BangumiWebLoginTest", "WakeupGuardTest",
        "TvPairingResponderTest", "TvPeersTest", "TvRemoteAppUpdateTest",
        "TvRemoteNearbyTest", "TvRemoteConsoleTest", "SettingsBackupFromDeviceTest",
        "StaleKeyedFetcherTest", "SettingsBackupLoginTest", "PairedDeviceGoneExtensionTest",
        "PlaybackLineageSelectionTest", "SourceSelectionExtensionTest", "RevisionMemoTest", "SelectionRunsTest",
        "UserProfileRegistryTest",
        "UpdateManagerTest",
    ],
    "danmaku/dandanplay": ["DandanplaySigningClockTest"],
    "app/shared/ui-settings": [
        "PickInstallableApksTest", "SelectUsableReleaseTest", "TestPackageApksTest", "UpdatePackagesTest",
        "ParallelDownloadTest", "CiUpdateCheckerTest", "CiUpdateCheckerNetworkTest", "CiArtifactArchiveTest",
        "UpdateCheckerLegacyReleaseSelectionTest", "VersionComparisonTest", "UpdateIntegrityTest",
        "UpdateCheckerPaginationTest",
        "AndroidReleaseVersionTest", "UpdateCheckerVersionCodeTest",
    ],
    "app/shared": ["ThemeSettingsPerformanceDefaultTest"],
    "app/shared/ui-tv": [
        "TouchSurfaceColorsTest", "TvLivingRoomTypographyTest",
        "WifiArrivalJobsTest", "TvReadyNoticesTest", "TvDetailsEpisodesPeekTest", "TvDetailsPageSwapTest",
        "SubscriptionWakeSlotTest", "TvCarouselTouchHoldTest", "RemoteNoticesTest", "RemoteNoticesForPhoneTest", "RemotePhoneLibraryTest",
        "RemoteControlPageSourcesTabTest", "RemoteDeviceMigrationTest", "RemoteSettingsBackupTest", "RemoteProfilesTest",
        "TvUpdateNoticeVersionTest", "TvUpdateSystemNoticeTest", "RemoteFileStreamTest", "TvBackgroundServicesTest",
        "RemoteReviewSubjectTest", "RemoteUpdateErrorsTest",
    ],
    "app/shared/video-player": ["ThrottledSourceLoadControlTest"],
}


def main():
    cmd = ["bash", "scripts/gradle-lock.sh"]
    for module, suites in SUITES.items():
        cmd.append(f":{module.replace('/', ':')}:testAndroidHostTest")
        filters = ["Dandanplay*Test"] if module == "danmaku/dandanplay" else suites
        for name in filters:
            cmd.extend(["--tests", f"*{name}"])
    cmd.extend([
        "-Pani.android.legacy=true", "-Pkotlin.compiler.execution.strategy=in-process",
        "-Dorg.gradle.jvmargs=-Xmx5g", "--console=plain", "--continue",
    ])
    result = subprocess.run(cmd, check=False)
    missing = []
    total = 0
    with open(os.getenv("GITHUB_STEP_SUMMARY", os.devnull), "a", encoding="utf-8") as summary:
        for module, required in SUITES.items():
            passed = {}
            for report in Path(module, "build/test-results/testAndroidHostTest").glob("TEST-*.xml"):
                root = ElementTree.parse(report).getroot()
                name = root.get("name").split(".")[-1]
                passed[name] = int(root.get("tests")) - sum(int(root.get(k, "0")) for k in ("skipped", "errors", "failures"))
                for case in root.findall("testcase"):
                    for failure in [*case.findall("failure"), *case.findall("error")]:
                        print(f"{module}/{name}/{case.get('name')}: {failure.get('message', '')}", flush=True)
                        print(failure.text or "", flush=True)
            missing.extend(f"{module}/{name}" for name in required if not passed.get(name))
            for name, count in sorted(passed.items()):
                total += count
                print(f"{module}/{name}: {count} passed")
                print(f"- {name} · {count} passed", file=summary)
        print(f"**{total} tests passed**", file=summary)
    if missing:
        raise SystemExit("Missing successful tests in " + ", ".join(missing))
    result.check_returncode()


if __name__ == "__main__":
    main()
