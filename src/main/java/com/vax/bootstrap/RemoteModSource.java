package com.vax.bootstrap;

import java.io.IOException;
import java.nio.file.Path;

interface RemoteModSource {
	RemoteMod fetch(LoaderConfig config) throws IOException;

	void download(RemoteMod mod, Path destination) throws IOException;
}
