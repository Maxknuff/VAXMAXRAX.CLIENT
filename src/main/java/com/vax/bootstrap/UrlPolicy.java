package com.vax.bootstrap;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Erlaubt ausschließlich HTTPS-Adressen des konfigurierten GitHub-Repositories
 * und die offiziellen Redirect-Hosts für Release-Dateien.
 */
final class UrlPolicy {
	private static final Set<String> REDIRECT_HOSTS = Set.of(
			"objects.githubusercontent.com",
			"release-assets.githubusercontent.com",
			"github-releases.githubusercontent.com"
	);

	private final Predicate<URI> initial;
	private final Predicate<URI> redirect;

	private UrlPolicy(Predicate<URI> initial, Predicate<URI> redirect) {
		this.initial = initial;
		this.redirect = redirect;
	}

	static UrlPolicy github(String repository) {
		Repository repo = Repository.parse(repository);
		return new UrlPolicy(uri -> allowedInitial(uri, repo), uri -> allowedRedirect(uri, repo));
	}

	/**
	 * Nur für Tests. Produktionscode nutzt {@link #github(String)}.
	 */
	static UrlPolicy permitting(Predicate<URI> allow) {
		return new UrlPolicy(allow, allow);
	}

	void check(URI uri, boolean redirectHop) {
		if (uri == null || uri.getScheme() == null || uri.getHost() == null) {
			throw new IllegalArgumentException("Download-Adresse ist ungültig.");
		}
		if (uri.getUserInfo() != null) {
			throw new IllegalArgumentException("Download-Adressen mit Benutzerdaten sind nicht erlaubt.");
		}
		boolean allowed = redirectHop ? redirect.test(uri) : initial.test(uri);
		if (!allowed) {
			throw new IllegalArgumentException("Download-Adresse liegt außerhalb des festgelegten GitHub-Repositories: " + uri.getHost());
		}
	}

	private static boolean allowedInitial(URI uri, Repository repo) {
		if (!"https".equalsIgnoreCase(uri.getScheme()) || !defaultHttpsPort(uri)) {
			return false;
		}
		String host = host(uri);
		String path = path(uri);
		if ("api.github.com".equals(host)) {
			return path.startsWith("/repos/" + repo.owner() + "/" + repo.name() + "/releases/");
		}
		if ("github.com".equals(host)) {
			return path.startsWith("/" + repo.owner() + "/" + repo.name() + "/releases/download/");
		}
		return false;
	}

	private static boolean allowedRedirect(URI uri, Repository repo) {
		if (allowedInitial(uri, repo)) {
			return true;
		}
		if (!"https".equalsIgnoreCase(uri.getScheme()) || !defaultHttpsPort(uri)) {
			return false;
		}
		return REDIRECT_HOSTS.contains(host(uri));
	}

	private static boolean defaultHttpsPort(URI uri) {
		return uri.getPort() == -1 || uri.getPort() == 443;
	}

	private static String host(URI uri) {
		return uri.getHost().toLowerCase(Locale.ROOT);
	}

	private static String path(URI uri) {
		String path = uri.getRawPath();
		return path == null ? "" : path;
	}

	record Repository(String owner, String name) {
		static Repository parse(String repository) {
			if (repository == null) {
				throw new IllegalArgumentException("GitHub-Repository fehlt.");
			}
			String[] parts = repository.split("/");
			if (parts.length != 2 || !part(parts[0]) || !part(parts[1])) {
				throw new IllegalArgumentException("GitHub-Repository muss die Form owner/name haben.");
			}
			return new Repository(parts[0], parts[1]);
		}

		private static boolean part(String value) {
			if (value.isEmpty() || ".".equals(value) || "..".equals(value)) {
				return false;
			}
			for (int i = 0; i < value.length(); i++) {
				char c = value.charAt(i);
				boolean ok = (c >= 'A' && c <= 'Z')
						|| (c >= 'a' && c <= 'z')
						|| (c >= '0' && c <= '9')
						|| c == '.' || c == '_' || c == '-';
				if (!ok) {
					return false;
				}
			}
			return true;
		}
	}
}
