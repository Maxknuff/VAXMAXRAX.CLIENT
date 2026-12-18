package com.vax.bootstrap;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class FabricVersionPredicate {
	private FabricVersionPredicate() {
	}

	static boolean matchesAny(List<String> predicates, String actualVersion) {
		if (predicates == null || predicates.isEmpty()) {
			return true;
		}
		for (String predicate : predicates) {
			if (matches(predicate, actualVersion)) {
				return true;
			}
		}
		return false;
	}

	static boolean matches(String predicate, String actualVersion) {
		if (predicate == null || predicate.isBlank()) {
			return true;
		}
		String trimmed = predicate.trim();
		if ("*".equals(trimmed)) {
			return true;
		}
		if (actualVersion == null || actualVersion.isBlank()) {
			return false;
		}
		String[] terms = trimmed.split("\\s+");
		for (String term : terms) {
			if (!matchesTerm(term, actualVersion)) {
				return false;
			}
		}
		return true;
	}

	private static boolean matchesTerm(String term, String actualVersion) {
		if ("*".equals(term)) {
			return true;
		}
		if (term.endsWith(".x") || term.endsWith(".X") || term.endsWith(".*")) {
			String prefix = term.substring(0, term.length() - 2);
			return matchesWildcardPrefix(prefix, actualVersion);
		}
		String op;
		String target;
		if (term.startsWith(">=") || term.startsWith("<=")) {
			op = term.substring(0, 2);
			target = term.substring(2).trim();
		} else if (term.startsWith(">") || term.startsWith("<") || term.startsWith("=") || term.startsWith("~") || term.startsWith("^")) {
			op = term.substring(0, 1);
			target = term.substring(1).trim();
		} else {
			op = "=";
			target = term;
		}
		if (target.isEmpty()) {
			return false;
		}

		VersionComparator.Relation rel = VersionComparator.compare(actualVersion, target);
		return switch (op) {
			case "=" -> rel == VersionComparator.Relation.SAME;
			case ">=" -> rel == VersionComparator.Relation.NEWER || rel == VersionComparator.Relation.SAME;
			case ">" -> rel == VersionComparator.Relation.NEWER;
			case "<=" -> rel == VersionComparator.Relation.OLDER || rel == VersionComparator.Relation.SAME;
			case "<" -> rel == VersionComparator.Relation.OLDER;
			case "~" -> (rel == VersionComparator.Relation.NEWER || rel == VersionComparator.Relation.SAME)
					&& component(actualVersion, 0) == component(target, 0)
					&& component(actualVersion, 1) == component(target, 1);
			case "^" -> (rel == VersionComparator.Relation.NEWER || rel == VersionComparator.Relation.SAME)
					&& component(actualVersion, 0) == component(target, 0);
			default -> false;
		};
	}

	private static boolean matchesWildcardPrefix(String prefix, String actualVersion) {
		List<Integer> expected = components(prefix);
		List<Integer> actual = components(actualVersion);
		if (expected.isEmpty() || actual.isEmpty()) {
			return false;
		}
		for (int i = 0; i < expected.size(); i++) {
			int actualValue = i < actual.size() ? actual.get(i) : 0;
			if (expected.get(i) != actualValue) {
				return false;
			}
		}
		return true;
	}

	private static int component(String version, int index) {
		List<Integer> parts = components(version);
		return index < parts.size() ? parts.get(index) : 0;
	}

	private static List<Integer> components(String version) {
		String normalized = VersionComparator.normalize(version);
		int dash = normalized.indexOf('-');
		String main = dash < 0 ? normalized : normalized.substring(0, dash);
		List<Integer> result = new ArrayList<>();
		if (main.isEmpty()) {
			return result;
		}
		for (String part : main.split("\\.")) {
			if (part.isEmpty()) {
				result.add(0);
				continue;
			}
			try {
				result.add(Integer.parseInt(part.toLowerCase(Locale.ROOT)));
			} catch (NumberFormatException exception) {
				result.add(0);
			}
		}
		return result;
	}
}
