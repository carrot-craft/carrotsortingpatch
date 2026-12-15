package io.github.countyclaaw4.carrotcraftsortingpatch.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtifactFamilyTest {
    @Test
    void familyIgnoresTheSupportedRangeLabel() {
        assertEquals("26.", UpdateManager.artifactFamily("+mc26.1-26.3"));
        assertEquals("26.", UpdateManager.artifactFamily("+mc26.1-26.4"));
        assertEquals("1.", UpdateManager.artifactFamily("+mc1.21.11"));
    }

    @Test
    void matchesReleaseAssetsOfTheSameLoaderAndFamily() {
        // v1.1.2 の成果物名（公開されているもの）
        String fabric26 = "carrotsortingpatch-fabric-1.1.2+mc26.1-26.3.jar";
        String forge26 = "carrotsortingpatch-forge-1.1.2+mc26.1-26.3.jar";
        String fabric1211 = "carrotsortingpatch-fabric-1.1.2+mc1.21.11.jar";

        assertTrue(UpdateManager.isSameArtifactFamily(fabric26, "carrotsortingpatch-fabric-", "26."));
        assertFalse(UpdateManager.isSameArtifactFamily(forge26, "carrotsortingpatch-fabric-", "26."));
        assertFalse(UpdateManager.isSameArtifactFamily(fabric1211, "carrotsortingpatch-fabric-", "26."));
        assertTrue(UpdateManager.isSameArtifactFamily(fabric1211, "carrotsortingpatch-fabric-", "1."));
        assertFalse(UpdateManager.isSameArtifactFamily(fabric26 + ".sig", "carrotsortingpatch-fabric-", "26."));
        assertFalse(UpdateManager.isSameArtifactFamily(null, "carrotsortingpatch-fabric-", "26."));
    }
}
