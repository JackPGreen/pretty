package com.sshtools.pretty.pricli;

import static com.sshtools.pretty.pricli.ResultData.result;

import java.util.Optional;
import java.util.concurrent.Callable;

import com.sshtools.pretty.TTY;
import com.sshtools.pretty.TTYRequest;

import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;

@Command(name = "new-window",
         aliases = { "nw" },
         footer = "%nAliases: nw",
         usageHelpAutoWidth = true, 
         mixinStandardHelpOptions = true, 
         description = "Open a new window.")
public class NewWindow implements Callable<String> {
	@ParentCommand
	private UICommands parent;
	
	@Option(names = { "-t", "--type" }, description = "Set the emulator type for the new tab.")
	private Optional<String> type;

	@Override
	public String call() throws Exception {
		return result(parent.tty().terminal().getUIToolkit().callOnToolkitThreadAndBlock(() -> {
			var bldr = new TTYRequest.Builder();
			type.ifPresent(bldr::withTermType);
			return parent.ttyContext().newWindow(Optional.of(bldr.build()));
		}).ttyContext().allTTYS().findFirst().map(TTY::ttyID).orElseThrow(() -> new IllegalStateException("No TTY created.")));
	}
}
