package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricVersionPredicateTest {
	@Test
	void evaluatesFabricSemVerPredicatesAccurately() {
		assertTrue(FabricVersionPredicate.matches("~26.3", "26.3"));
		assertTrue(FabricVersionPredicate.matches("~26.3", "26.3.1"));
		assertFalse(FabricVersionPredicate.matches("~26.3", "26.4"));
		assertFalse(FabricVersionPredicate.matches("~26.3", "26.2"));

		assertTrue(FabricVersionPredicate.matches(">=0.20.1", "0.20.1"));
		assertTrue(FabricVersionPredicate.matches(">=0.20.1", "0.21.0"));
		assertFalse(FabricVersionPredicate.matches(">=0.20.1", "0.20.0"));

		assertTrue(FabricVersionPredicate.matches(">=0.169.4+26.3", "0.169.4+26.3"));
		assertTrue(FabricVersionPredicate.matches(">=0.169.4+26.3", "0.170.0+26.3"));
		assertFalse(FabricVersionPredicate.matches(">=0.169.4+26.3", "0.169.3+26.3"));

		assertTrue(FabricVersionPredicate.matches("^1.2.3", "1.9.0"));
		assertFalse(FabricVersionPredicate.matches("^1.2.3", "2.0.0"));

		assertTrue(FabricVersionPredicate.matches("26.3.x", "26.3.2"));
		assertFalse(FabricVersionPredicate.matches("26.3.x", "26.4.0"));

		assertTrue(FabricVersionPredicate.matches(">=1.0.0 <2.0.0", "1.5.0"));
		assertFalse(FabricVersionPredicate.matches(">=1.0.0 <2.0.0", "2.0.0"));

		assertTrue(FabricVersionPredicate.matchesAny(List.of("26.2", "~26.3"), "26.3.1"));
		assertTrue(FabricVersionPredicate.matches("*", "anything"));
	}
}
