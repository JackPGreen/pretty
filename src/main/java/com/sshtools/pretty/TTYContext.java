package com.sshtools.pretty;

import java.io.Closeable;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import org.jline.reader.History;

import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.stage.Stage;

public interface TTYContext extends Closeable {
	
	public record HistoryConfig(Path path, int maxSize,  History history) {}
	
	HistoryConfig history(String name);
	
	Node content();
	
	Stream<TTY> allTTYS();

	AppContext getContainer();
	
	PrettyAppWindow appWindow();

	default TTY newTab() {
		return newTab(new TTYRequest.Builder().build());
	}

	TTY newTab(TTYRequest request);

	void detachTab(TTY tty);

	default PrettyAppWindow newWindow() {
		return newWindow(Optional.of(new TTYRequest.Builder().build()));
	}

	PrettyAppWindow newWindow(Optional<TTYRequest> request);

	Stage stage();

	Optional<TTY> activeTty();

	TTY renameTab(TTY tty);
	
	void close();

	TTY splitTab(TTY other, TTYRequest request, Orientation orientation);

}
