package com.vax.bootstrap;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser für die JSON-Teilmenge, die Konfiguration und die GitHub-Release-API brauchen.
 */
final class Json {
	private final String text;
	private int index;

	private Json(String text) {
		this.text = text;
	}

	static Value parse(String text) {
		Json parser = new Json(text);
		parser.skipSpace();
		Value value = parser.readValue();
		parser.skipSpace();
		if (!parser.done()) {
			throw parser.error("Unerwartetes Zeichen nach dem JSON-Wert");
		}
		return value;
	}

	static String escape(String value) {
		StringBuilder out = new StringBuilder(value.length() + 8);
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '"' -> out.append("\\\"");
				case '\\' -> out.append("\\\\");
				case '\b' -> out.append("\\b");
				case '\f' -> out.append("\\f");
				case '\n' -> out.append("\\n");
				case '\r' -> out.append("\\r");
				case '\t' -> out.append("\\t");
				default -> {
					if (c < 0x20) {
						out.append(String.format("\\u%04x", (int) c));
					} else {
						out.append(c);
					}
				}
			}
		}
		return out.toString();
	}

	private Value readValue() {
		skipSpace();
		if (done()) {
			throw error("Unerwartetes Ende");
		}
		char c = text.charAt(index);
		return switch (c) {
			case '{' -> readObject();
			case '[' -> readArray();
			case '"' -> new StringValue(readString());
			case 't' -> readLiteral("true", BoolValue.TRUE);
			case 'f' -> readLiteral("false", BoolValue.FALSE);
			case 'n' -> readLiteral("null", NullValue.INSTANCE);
			default -> {
				if (c == '-' || (c >= '0' && c <= '9')) {
					yield new NumberValue(readNumber());
				}
				throw error("Unerwartetes Zeichen");
			}
		};
	}

	private ObjectValue readObject() {
		index++;
		Map<String, Value> fields = new LinkedHashMap<>();
		skipSpace();
		if (consume('}')) {
			return new ObjectValue(fields);
		}
		while (true) {
			skipSpace();
			if (done() || text.charAt(index) != '"') {
				throw error("Objektschlüssel erwartet");
			}
			String key = readString();
			skipSpace();
			if (!consume(':')) {
				throw error("':' nach dem Schlüssel erwartet");
			}
			fields.put(key, readValue());
			skipSpace();
			if (consume('}')) {
				return new ObjectValue(fields);
			}
			if (!consume(',')) {
				throw error("',' oder '}' erwartet");
			}
		}
	}

	private ArrayValue readArray() {
		index++;
		List<Value> values = new ArrayList<>();
		skipSpace();
		if (consume(']')) {
			return new ArrayValue(values);
		}
		while (true) {
			values.add(readValue());
			skipSpace();
			if (consume(']')) {
				return new ArrayValue(values);
			}
			if (!consume(',')) {
				throw error("',' oder ']' erwartet");
			}
		}
	}

	private String readString() {
		index++;
		StringBuilder out = new StringBuilder();
		while (!done()) {
			char c = text.charAt(index++);
			if (c == '"') {
				return out.toString();
			}
			if (c == '\\') {
				if (done()) {
					throw error("Unvollständige Escape-Sequenz");
				}
				char escaped = text.charAt(index++);
				switch (escaped) {
					case '"', '\\', '/' -> out.append(escaped);
					case 'b' -> out.append('\b');
					case 'f' -> out.append('\f');
					case 'n' -> out.append('\n');
					case 'r' -> out.append('\r');
					case 't' -> out.append('\t');
					case 'u' -> out.append(readUnicode());
					default -> throw error("Ungültige Escape-Sequenz");
				}
			} else if (c < 0x20) {
				throw error("Steuerzeichen in einer Zeichenkette");
			} else {
				out.append(c);
			}
		}
		throw error("Zeichenkette nicht geschlossen");
	}

	private char readUnicode() {
		if (index + 4 > text.length()) {
			throw error("Unvollständiges Unicode-Escape");
		}
		int code = 0;
		for (int i = 0; i < 4; i++) {
			char c = text.charAt(index++);
			code <<= 4;
			if (c >= '0' && c <= '9') {
				code += c - '0';
			} else if (c >= 'a' && c <= 'f') {
				code += c - 'a' + 10;
			} else if (c >= 'A' && c <= 'F') {
				code += c - 'A' + 10;
			} else {
				throw error("Ungültiges Unicode-Escape");
			}
		}
		return (char) code;
	}

	private String readNumber() {
		int start = index;
		if (text.charAt(index) == '-') {
			index++;
		}
		if (done() || !digit()) {
			throw error("Ziffer erwartet");
		}
		if (text.charAt(index) == '0') {
			index++;
		} else {
			while (!done() && digit()) {
				index++;
			}
		}
		if (!done() && text.charAt(index) == '.') {
			index++;
			if (done() || !digit()) {
				throw error("Ziffer nach dem Dezimalpunkt erwartet");
			}
			while (!done() && digit()) {
				index++;
			}
		}
		if (!done() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
			index++;
			if (!done() && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
				index++;
			}
			if (done() || !digit()) {
				throw error("Ziffer im Exponenten erwartet");
			}
			while (!done() && digit()) {
				index++;
			}
		}
		return text.substring(start, index);
	}

	private Value readLiteral(String literal, Value value) {
		if (!text.startsWith(literal, index)) {
			throw error(literal + " erwartet");
		}
		index += literal.length();
		return value;
	}

	private boolean digit() {
		char c = text.charAt(index);
		return c >= '0' && c <= '9';
	}

	private boolean consume(char expected) {
		if (!done() && text.charAt(index) == expected) {
			index++;
			return true;
		}
		return false;
	}

	private void skipSpace() {
		while (!done()) {
			char c = text.charAt(index);
			if (c != ' ' && c != '\n' && c != '\r' && c != '\t') {
				return;
			}
			index++;
		}
	}

	private boolean done() {
		return index >= text.length();
	}

	private IllegalArgumentException error(String message) {
		return new IllegalArgumentException(message + " an Position " + index);
	}

	sealed interface Value permits ObjectValue, ArrayValue, StringValue, NumberValue, BoolValue, NullValue {
		default ObjectValue object() {
			throw new IllegalArgumentException("JSON-Objekt erwartet");
		}

		default ArrayValue array() {
			throw new IllegalArgumentException("JSON-Array erwartet");
		}

		default String string() {
			throw new IllegalArgumentException("JSON-Zeichenkette erwartet");
		}

		default String number() {
			throw new IllegalArgumentException("JSON-Zahl erwartet");
		}

		default boolean bool() {
			throw new IllegalArgumentException("JSON-Boolean erwartet");
		}
	}

	record ObjectValue(Map<String, Value> fields) implements Value {
		@Override
		public ObjectValue object() {
			return this;
		}

		Value get(String key) {
			return fields.get(key);
		}

		String string(String key) {
			Value value = fields.get(key);
			return value == null ? "" : value.string();
		}

		boolean bool(String key, boolean fallback) {
			Value value = fields.get(key);
			return value == null ? fallback : value.bool();
		}

		long number(String key, long fallback) {
			Value value = fields.get(key);
			if (value == null) {
				return fallback;
			}
			String raw = value.number();
			int dot = raw.indexOf('.');
			int exp = raw.indexOf('e');
			if (exp < 0) {
				exp = raw.indexOf('E');
			}
			String whole = raw;
			if (dot >= 0) {
				whole = raw.substring(0, dot);
			}
			if (exp >= 0 && (dot < 0 || exp < dot)) {
				whole = raw.substring(0, exp);
			}
			try {
				return Long.parseLong(whole);
			} catch (NumberFormatException exception) {
				throw new IllegalArgumentException("Zahl passt nicht in einen Long: " + raw);
			}
		}
	}

	record ArrayValue(List<Value> values) implements Value {
		@Override
		public ArrayValue array() {
			return this;
		}
	}

	record StringValue(String value) implements Value {
		@Override
		public String string() {
			return value;
		}
	}

	record NumberValue(String raw) implements Value {
		@Override
		public String number() {
			return raw;
		}
	}

	enum BoolValue implements Value {
		TRUE(true),
		FALSE(false);

		private final boolean value;

		BoolValue(boolean value) {
			this.value = value;
		}

		@Override
		public boolean bool() {
			return value;
		}
	}

	enum NullValue implements Value {
		INSTANCE
	}
}
