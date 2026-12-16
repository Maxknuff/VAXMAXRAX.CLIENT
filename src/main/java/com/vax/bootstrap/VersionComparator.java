package com.vax.bootstrap;

import java.util.ArrayList;
import java.util.List;

/**
 * Vergleicht Release-Tags nach SemVer-Vorrang. Build-Metadaten nach {@code +} werden ignoriert.
 */
final class VersionComparator {
	enum Relation {
		NEWER,
		SAME,
		OLDER
	}

	private VersionComparator() {
	}

	static String normalize(String tag) {
		if (tag == null) {
			return "";
		}
		String value = tag.trim();
		if (value.length() > 1 && (value.charAt(0) == 'v' || value.charAt(0) == 'V')) {
			value = value.substring(1);
		}
		int plus = value.indexOf('+');
		if (plus >= 0) {
			value = value.substring(0, plus);
		}
		return value;
	}

	static Relation compare(String leftTag, String rightTag) {
		String left = normalize(leftTag);
		String right = normalize(rightTag);
		if (left.isEmpty() && right.isEmpty()) {
			return Relation.SAME;
		}
		if (left.isEmpty()) {
			return Relation.OLDER;
		}
		if (right.isEmpty()) {
			return Relation.NEWER;
		}

		String leftMain = main(left);
		String rightMain = main(right);
		int mainOrder = compareIdentifiers(split(leftMain), split(rightMain), true);
		if (mainOrder != 0) {
			return mainOrder > 0 ? Relation.NEWER : Relation.OLDER;
		}

		String leftPre = pre(left);
		String rightPre = pre(right);
		if (leftPre.isEmpty() && rightPre.isEmpty()) {
			return Relation.SAME;
		}
		if (leftPre.isEmpty()) {
			return Relation.NEWER;
		}
		if (rightPre.isEmpty()) {
			return Relation.OLDER;
		}
		int preOrder = compareIdentifiers(split(leftPre), split(rightPre), false);
		if (preOrder > 0) {
			return Relation.NEWER;
		}
		if (preOrder < 0) {
			return Relation.OLDER;
		}
		return Relation.SAME;
	}

	private static String main(String version) {
		int dash = version.indexOf('-');
		return dash < 0 ? version : version.substring(0, dash);
	}

	private static String pre(String version) {
		int dash = version.indexOf('-');
		return dash < 0 ? "" : version.substring(dash + 1);
	}

	private static List<String> split(String value) {
		List<String> parts = new ArrayList<>();
		if (value.isEmpty()) {
			return parts;
		}
		int start = 0;
		for (int i = 0; i <= value.length(); i++) {
			if (i == value.length() || value.charAt(i) == '.') {
				parts.add(value.substring(start, i));
				start = i + 1;
			}
		}
		return parts;
	}

	private static int compareIdentifiers(List<String> left, List<String> right, boolean missingIsZero) {
		int count = Math.max(left.size(), right.size());
		for (int i = 0; i < count; i++) {
			String a = i < left.size() ? left.get(i) : "";
			String b = i < right.size() ? right.get(i) : "";
			if (a.isEmpty() && b.isEmpty()) {
				continue;
			}
			if (a.isEmpty() || b.isEmpty()) {
				if (!missingIsZero) {
					return a.isEmpty() ? -1 : 1;
				}
				if (a.isEmpty()) {
					a = "0";
				}
				if (b.isEmpty()) {
					b = "0";
				}
			}
			boolean aNumber = isNumber(a);
			boolean bNumber = isNumber(b);
			if (aNumber && bNumber) {
				int order = Long.compare(Long.parseLong(a), Long.parseLong(b));
				if (order != 0) {
					return order;
				}
			} else if (aNumber) {
				return -1;
			} else if (bNumber) {
				return 1;
			} else {
				int order = a.compareTo(b);
				if (order != 0) {
					return order;
				}
			}
		}
		return 0;
	}

	private static boolean isNumber(String value) {
		if (value.isEmpty()) {
			return false;
		}
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c < '0' || c > '9') {
				return false;
			}
		}
		return true;
	}

}
