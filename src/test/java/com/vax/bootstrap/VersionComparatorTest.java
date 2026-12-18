package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VersionComparatorTest {
	@Test
	void comparesSemVerVersionsAndBuildMetadata() {
		assertEquals(VersionComparator.Relation.NEWER, VersionComparator.compare("v1.1.0", "1.0.9"));
		assertEquals(VersionComparator.Relation.NEWER, VersionComparator.compare("1.10.0", "1.2.0"));
		assertEquals(VersionComparator.Relation.SAME, VersionComparator.compare("v1.2.0+mc26.3", "1.2.0+build42"));
		assertEquals(VersionComparator.Relation.OLDER, VersionComparator.compare("1.2.0-beta.1", "1.2.0"));
		assertEquals(VersionComparator.Relation.NEWER, VersionComparator.compare("1.2.0-rc.2", "1.2.0-rc.1"));
		assertEquals(VersionComparator.Relation.NEWER, VersionComparator.compare("1.0.0", ""));
	}
}
