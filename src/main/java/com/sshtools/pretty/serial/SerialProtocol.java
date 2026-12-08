package com.sshtools.pretty.serial;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.EnumSet;
import java.util.Optional;

import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sshtools.pretty.Status;
import com.sshtools.pretty.Status.Unit;
import com.sshtools.pretty.Status.Width;
import com.sshtools.pretty.Strings;
import com.sshtools.pretty.TTY;
import com.sshtools.pretty.TerminalProtocol;
import com.sshtools.pretty.pricli.serial.ActiveSerialPort;
import com.sshtools.terminal.api.Emulator;
import com.sshtools.terminal.emulation.TerminalOutputStream;
import com.sshtools.terminal.vt.javafx.JavaFXTerminalPanel;

import serial.ffm.SerialPort;
import serial.ffm.SerialPort.SerialEvent;


public class SerialProtocol implements TerminalProtocol, Status.Element {

	static Logger LOG = LoggerFactory.getLogger(SerialProtocol.class);

	private TTY tty;
	private Thread thread;
	private final ActiveSerialPort port;
	private final String name;
	private boolean disconnecting;
	private Emulator<?, ?, ?> viewport;
	private final InputStream in;
	private final OutputStream out;
	private boolean closed;
	private final Thread monitor;

	public SerialProtocol(ActiveSerialPort port) {
		this.port = port;
		name = port.toString();
		in = port.port().inputStream();
		out = port.port().outputStream();
		try {
			port.port().events(EnumSet.allOf(SerialEvent.class), disconnecting);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		monitor = new Thread(() -> {
			try {
				while(!closed) {
					var evts = port.port().waitEvent();
					for(var evt : evts) {
						event(evt);
					}
				}
			}
			catch (Exception e) {
				if(!closed) {
					LOG.error("Serial monitor thread failed.", e);
				}
			}
		}, "SerialProtocol-" + name);
	}

	@Override
	public void attach(TTY tty) {
		if (this.tty != null)
			throw new IllegalStateException("Already connected to serial console.");

		this.tty = tty;

		thread = Thread.currentThread();
		disconnecting = false;

		var terminal = tty.terminal();
		viewport = terminal.getViewport();
		tty.status().add(this);

		viewport.setInput(this::send);
	}

	@Override
	public void send(byte[] data, int off, int len) {
		try {
			out.write(data, off, len);
		} catch (Exception e) {
			LOG.error("Failed to write to destination.", e);
		}
	}

	@Override
	public void decode() throws Exception {
		try {
			in.transferTo(new TerminalOutputStream(viewport));
		} catch (IOException e) {
			if (!disconnecting)
				throw new UncheckedIOException(e);
		} finally {
			LOG.info("Out of serial loop.");
			disconnecting = false;
		}
	}

	@Override
	public void detach() {
		if (this.tty == null)
			throw new IllegalStateException("Not connected to serial port.");

		try {
			LOG.info("Detaching serial protocol from port {}", port.toString());
			tty.status().remove(this);
			disconnecting = true;
			var terminal = tty.terminal();
			var viewport = terminal.getViewport();
			viewport.setInput(null);
		} finally {
			tty = null;
		}
	}

	@Override
	public boolean isAttached() {
		return tty != null;
	}

	@Override
	public void close() {
		closed = true;
		monitor.interrupt();
		if (this.tty != null) {
			detach();
		}
		thread.interrupt();
		port.port().close();
	}

	@Override
	public String displayName() {
		return name;
	}

	@Override
	public Optional<String> canClose() {
		return Optional.empty();
	}

	public ActiveSerialPort port() {
		return port;
	}

	@Override
	public Width width() {
		return new Width(Unit.COLUMNS, 24);
	}

	@Override
	public void draw(Emulator<JavaFXTerminalPanel, ?, ?> vp, int cols) throws IOException {
		var bldr = new AttributedStringBuilder();
		bldr.style(AttributedStyle.INVERSE);
		bldr.append(Strings.trimPad(String.format("%-10s %7d %s", displayName(), baudRate(), mnemonics()), cols));
		bldr.style(AttributedStyle.INVERSE_OFF);
		vp.write(bldr.toAnsi().getBytes(vp.getCharacterSet()));
	}
	
	private void event(SerialEvent event) {
//		if (event.getEventType() == SerialPortEvent.BI || event.getEventType() == SerialPortEvent.OE
//				|| event.getEventType() == SerialPortEvent.FE || event.getEventType() == SerialPortEvent.PE) {
//			LOG.warn("Serial port {} error: {}", port.getName(), event.getEventType());
//		}
		tty.terminal().getViewport().enqueue(() -> {
			tty.status().redraw(false);			
		});

	}

	private int baudRate() {
		try {
			return port.port().baudRate();
		} catch (IOException e) {
			return 0;
		}
	}

	private String mnemonics() {
		var b = new StringBuffer();
		try {
			b.append(port.port().dataBits());
			b.append(port.port().parity().name().toUpperCase().charAt(0));
			b.append(port.port().stopBits().ordinal() + 1);
			b.append(port.port().flowControl().name().toUpperCase().charAt(0));
			var lineState = port.port().status(serial.ffm.SerialPort.Status.Line);
			if((lineState & SerialPort.LINE_DCD) != 0) {
				b.append(" CD");
			}
			if((lineState & SerialPort.LINE_DCD) != 0) {
				b.append(" CTS");
			}
			if((lineState & SerialPort.LINE_DSR) != 0) {
				b.append(" DSR");
			}
			if((lineState & SerialPort.DTR) != 0) {
				b.append(" DTR");
			}
			if((lineState & SerialPort.LINE_RING) != 0) {
				b.append(" RI");
			}
			if((lineState & SerialPort.RTS) != 0) {
				b.append(" RTS");
			}
			return b.toString();
		}
		catch (IOException e) {
			if(LOG.isDebugEnabled()) {
				LOG.debug("Failed to get serial port mnemonics.", e);
			}
			return "ERR";
		}
	}

	@Override
	public void cwd(String cwd) {
	}
}
