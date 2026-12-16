package com.vax.bootstrap;

import java.net.URI;

record RemoteMod(String version, String assetName, URI downloadUri, String sha256) {
}
