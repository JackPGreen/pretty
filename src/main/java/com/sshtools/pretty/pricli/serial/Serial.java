package com.sshtools.pretty.pricli.serial;

import static com.sshtools.pretty.pricli.ResultData.resultMessage;
import static javafx.application.Platform.runLater;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.MessageFormat;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;

import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sshtools.pretty.Constants;
import com.sshtools.pretty.pricli.ConnectionCommands;
import com.sshtools.pretty.pricli.Styling;
import com.sshtools.pretty.serial.SerialProtocol;

import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;
import serial.ffm.SerialPort;
import serial.ffm.SerialPort.FlowControl;
import serial.ffm.SerialPort.Parity;
import serial.ffm.SerialPort.StopBits;

@Command(name = "serial", 
         aliases = { "se" },
         footer = "%nAliases: se",
         usageHelpAutoWidth = true, 
         mixinStandardHelpOptions = true, 
         description = "Connect to serial devices.",
				subcommands = { 
						Serial.Ports.class, 
						Serial.Connect.class, 
						Serial.Disconnect.class, 
						Serial.Set.class 
				})
public class Serial implements Callable<Integer> {
	static Logger LOG = LoggerFactory.getLogger(Serial.class);
	
	private final static AtomicInteger counter = new AtomicInteger(1);
	
	final static ResourceBundle RESOURCES = ResourceBundle.getBundle(Serial.class.getName());

	@Parameters(index = "0", arity = "0..1", paramLabel = "PORT", description = "The serial port. Use 'ports' sub-command to list ports.")
	private Optional<String> port;

	@ParentCommand
	private ConnectionCommands parent;

	private Optional<SerialProtocol> active = Optional.empty();
	
	@Override
	public Integer call() throws Exception {
		if (port.isPresent()) {
			var portStr = port.get();
			if (active.isPresent() && portStr.equals(active.get().displayName())) {
				printPort(active.get().port().port());
			} else {
				var port = SerialPort.open(portStr);
				try {
					printPort(port);
				} finally {
					port.close();
				}
			}
		} else {
			active.ifPresentOrElse(
					a -> Styling.styled(MessageFormat.format(RESOURCES.getString("active"), a.displayName()))
							.println(parent.cli().jline()),
					() -> Styling.styled(RESOURCES.getString("inactive")).println(parent.cli().jline()));
		}
		
		return 0;
	}

	private void printPort(SerialPort port) { 
		try {
			printValue("br", "baud-rate", String.valueOf(port.baudRate()));
			printValue("db", "data-bits", String.valueOf(port.dataBits()));
			printValue("p", "parity", port.parity().name());
			printValue("sb", "stop-bits", port.stopBits().name());
			printValue("fl", "flow-ctl", port.flowControl().name());
		}
		catch(IOException e) {
			throw new UncheckedIOException(e);
		}
//		printValue("ib", "in-buffer-size", String.valueOf(port.ingetInputBufferSize()));
//		printValue("ob", "out-buffer-size", String.valueOf(port.getOutputBufferSize()));
//		printValue("rf", "recv-framing-byte", String.valueOf(port.getReceiveFramingByte()));
//		printValue("rt", "recv-threshold", String.valueOf(port.getReceiveThreshold()));
//		printValue("r", "recv-timeout", String.valueOf(port.getReceiveTimeout()));
	}

	private void printValue(String abrv, String name, String value) {
		var cli = parent.cli();
		var jline = cli.jline();
		var as = new AttributedStringBuilder();
		as.style(new AttributedStyle().faint());
		as.append(String.format("[%-2s] ", abrv));
		as.style(new AttributedStyle().faintOff());
		as.append(String.format("%-18s = ", name));
		as.style(new AttributedStyle().bold());
		as.append(value);
		as.style(new AttributedStyle().boldOff());
		as.println(jline);
	}

	@Command(name = "ports", aliases = {
			"ps", "ls", "list" }, usageHelpAutoWidth = true, description = "List available and in use ports.")
	public final static class Ports implements Callable<Integer> {
		
		public final static class PortOptions {
			@Option(names = {"-a", "--available" }, required = true)
			private boolean available;
			@Option(names = {"-u", "--in-use" }, required = true)
			private boolean inUse;
		}
		
		@ArgGroup(exclusive = true)
		private PortOptions portOptions;

		@ParentCommand
		private Serial parent;

		@Override
		public Integer call() throws Exception {
			var jline = parent.parent.cli().jline();
			var e = SerialPort.availablePorts();
			for(var portId : e)  {
//				if (portId.getPortType() == CommPortIdentifier.PORT_SERIAL) {
//					var as = new AttributedStringBuilder();
//					as.append(String.format("%-20s", portId.getName()));
//					if (portId.isCurrentlyOwned() && (portOptions == null ||(portOptions.inUse))) {
//						as.style(new AttributedStyle().faint());
//						var mine = parent.active.isPresent() && parent.active.get().displayName().equals(portId.getName());
//						if (mine) {
//							as.style(new AttributedStyle().underline());
//						}
//						as.append(MessageFormat.format(RESOURCES.getString("owned"), portId.getCurrentOwner()));
//						as.style(new AttributedStyle().faintOff());
//						if (mine) {
//							as.style(new AttributedStyle().underlineOff());
//						}
//						as.println(jline);
//					} else if (!portId.isCurrentlyOwned() && (portOptions == null || (portOptions.available))) {
//						as.style(AttributedStyle.BOLD);
//						as.append(RESOURCES.getString("available"));
//						as.style(AttributedStyle.BOLD_OFF);
//						as.println(jline);
//					}
//				}
				
				var as = new AttributedStringBuilder();
				as.style(AttributedStyle.BOLD);
				as.append(portId.name());
				as.style(AttributedStyle.BOLD_OFF);
				as.println(jline);
			}
			return null;
		}

	}

	@Command(name = "set", aliases = {
			"s" }, usageHelpAutoWidth = true, description = "Set serial port parameters.")
	public static class Set implements Callable<Integer> {

		@ParentCommand
		protected Serial parent;
		
		@Option(names = {"--baud-rate", "baud-rate", "br", "-br", "--br" }, paramLabel = "BITS_PER_SECOND", description = "Baud rate in bits per second.")
		private Optional<Integer> baudRate;
		
		@Option(names = {"--data-bits", "data-bits", "db", "-db", "--db" }, paramLabel = "DATA_BITS", description = "Data bits.")
		private Optional<Integer> dataBits;
		
		@Option(names = {"--stop-bits", "stop-bits", "sb", "-sb", "--sb" }, paramLabel = "STOP_BITS", description = "Stop bits.")
		private Optional<StopBits> stopBits;
		
		@Option(names = {"--parity", "parity", "pt", "-pt", "--pt" }, paramLabel = "PARITY", description = "Parity.")
		private Optional<Parity> parity;
		
		@Option(names = {"--flow", "flow", "fo", "-fo", "--fo" }, paramLabel = "FLOW", description = "Flow control.")
		private Optional<FlowControl> flow;
		
		@Option(names = {"-N", "--nosave" }, paramLabel = "BOOLEAN",  description = "Do not save any configuration permanently.")
		private boolean noSave;
		
		@Override
		public Integer call() throws Exception {
			ActiveSerialPort portToConfigure;
			var port = parent.port;
			if(port.isPresent()) {
				portToConfigure = new ActiveSerialPort(port.get(), SerialPort.open(port.get()));
			}
			else {
				if(parent.active.isPresent()) {
					portToConfigure = parent.active.get().port();
				}
				else {
					throw new IllegalStateException(RESOURCES.getString("noneActive"));
				}
			}
			try {
				configurePort(portToConfigure);
				resultMessage(Styling.styled(MessageFormat.format(RESOURCES.getString("configured"), portToConfigure.id())).toAttributedString());
				return 0;
			}
			catch(Exception e) {
				e.printStackTrace();
				throw e;
			}
			finally {
				if(port.isPresent()) {
					portToConfigure.port().close();
				}
			}
		}
		
		protected void configurePort(ActiveSerialPort serialPort) {
			var config = parent.parent.tty().ttyContext().getContainer().getConfiguration().port(serialPort.id());

			try {
				serialPort.port().baudRate(baudRate.orElseGet(() -> config.getInt(Constants.BAUD_RATE_KEY)));
				serialPort.port().dataBits(dataBits.orElseGet(() -> config.getInt(Constants.DATA_BITS_KEY)));
				serialPort.port().stopBits(stopBits.orElseGet(() -> config.getEnum(StopBits.class, Constants.STOP_BITS_KEY)));
				serialPort.port().parity(parity.orElseGet(() -> config.getEnum(Parity.class, Constants.PARITY_KEY)));
				serialPort.port().flowControl(flow.orElseGet(() -> config.getEnum(FlowControl.class, Constants.FLOW_KEY)));
				
				if(!noSave) {
					config.put(Constants.BAUD_RATE_KEY, serialPort.port().baudRate());
					config.put(Constants.DATA_BITS_KEY, serialPort.port().dataBits());
					config.putEnum(Constants.STOP_BITS_KEY, serialPort.port().stopBits());
					config.putEnum(Constants.PARITY_KEY, serialPort.port().parity());
					config.putEnum(Constants.FLOW_KEY, serialPort.port().flowControl());
				}
			}
			catch(IOException e) {
				throw new UncheckedIOException(e);
			}
		}

	}

	@Command(name = "connect", aliases = {
			"c" }, usageHelpAutoWidth = true, description = "Connect to serial port.")
	public final static class Connect extends Set {
		
		@ParentCommand
		private Serial parent;
		
		@Option(names = {"-t","--timeout"}, description = "Connect timeout in seconds.", paramLabel = "TIMEOUT")
		private Optional<Integer> timeout;
		
		@Option(names = {"-H", "--no-pop"}, paramLabel = "NUMBER", description="Do not automatically return to the emulator on successful connection.")
		private boolean noPop;

		@Parameters(index = "0", arity = "0..1", paramLabel = "PORT", description = "The serial port to connect. Use 'ports' sub-command to list ports. If not supplied, first port found is used.")
		private Optional<String> port;

		@Override
		public Integer call() throws Exception {
			if(parent.active.isPresent()) {
				if(parent.active.get().displayName().equals(port)) {
					throw new IllegalStateException(MessageFormat.format(RESOURCES.getString("alreadyConnected"), port));
				}
				else {
					throw new IllegalStateException(MessageFormat.format(RESOURCES.getString("connectedToOther"), parent.active.get().displayName(), port));
				}
			}

			if(parent.parent.tty().protocols().size() > 1) {
				throw new IllegalStateException(MessageFormat.format(RESOURCES.getString("connectedToOther"), parent.parent.tty().protocol().displayName()));
			}
			
			try {
				LOG.info("Connecting to {} with timeout {} seconds.", port, timeout.orElse(60));
				var portId = port.orElseGet(() -> {
					var en = SerialPort.portIdentifiers().iterator();
					if (en.hasNext()) {
						
						var firstPort = (String) en.next();
						var history = parent.parent.tty().ttyContext().history("serial-ports");
						var parentReader = parent.parent.cli().reader();
						var serialPortReader = LineReaderBuilder.builder()
								.history(history.history())
								.terminal(parentReader.getTerminal())
								.variable(LineReader.HISTORY_FILE, history.path())
								.variable(LineReader.HISTORY_SIZE, history.maxSize())
								.build();

						while(true) {
							var dest = serialPortReader.readLine(
									Styling.styled(RESOURCES.getString("port")).toAnsi(parent.parent.cli().jline()),
									Styling.styled(MessageFormat.format(RESOURCES.getString("port.right"), firstPort))
											.toAnsi(parent.parent.cli().jline()),
									(Character) null, null);
							if(dest.equals("")) {
								return firstPort;
							}
							else {
								if(SerialPort.portIdentifiers().contains(dest)) {
									return dest;
								}
								else {
									parent.parent.cli().printError(MessageFormat.format(RESOURCES.getString("noSuchPort"), dest));
								}
							}
							
							return firstPort;
						}
					} else {
						throw new IllegalStateException(RESOURCES.getString("noPorts"));
					}
				});
//				if(portId.isCurrentlyOwned()) {
//					throw new IllegalStateException(MessageFormat.format(RESOURCES.getString("inUse"), portId.getName(), portId.getCurrentOwner()));
//				}
				var serialPort = SerialPort.open(portId);
				var activePort = new ActiveSerialPort(portId, serialPort);
//				serialPort.timeouts(new Timeouts());
//						//timeout.map(t -> t.intValue() * 1000).orElse(60000));
				try {
					configurePort(activePort);
					var proto = new SerialProtocol(new ActiveSerialPort(portId, serialPort));
					parent.active = Optional.of(proto);
					resultMessage(Styling.styled(MessageFormat.format(RESOURCES.getString("connected"), portId, proto.port().port().baudRate())).toAttributedString());
	
					if(!noPop) {
						runLater(parent.parent.cli()::close);
					}
	
					if (parent.parent.cli().isInteractive()) {
						new Thread(() -> {
							parent.parent.tty().protocol(proto);
						}, "Serial-" + counter.getAndIncrement()).start();
					}
					else {
						parent.parent.tty().protocol(proto);
					}
				}
				catch(Exception e) {
					try {
						serialPort.close();
					}
					catch(Exception e2) {
					}
					parent.active = Optional.empty();
					throw e;
				}
				
				
				return 0;
			}
			catch(Exception e) {
				LOG.error("Failed.", e);
				throw e;
			}				
		}

	}

	@Command(name = "disconnect", aliases = {
			"d", "dc" }, usageHelpAutoWidth = true, description = "Disconnect from serial port.")
	public final static class Disconnect implements Callable<Integer> {
		
		@ParentCommand
		private Serial parent;
		
		@Override
		public Integer call() throws Exception {
			if(parent.active.isPresent()) {
				var port = parent.active.get();
				try {
					port.close();
				}
				finally {
					parent.active = Optional.empty();
				}
				resultMessage(Styling.styled(MessageFormat.format(RESOURCES.getString("disconnected"), port.displayName())).toAttributedString());
			}
			else {
				throw new IllegalStateException(RESOURCES.getString("notConnected"));
			}
			return 0;
		}

	}
}
