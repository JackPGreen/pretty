package com.sshtools.pretty.pricli;

import static com.sshtools.pretty.pricli.ResultData.result;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;

import com.sshtools.pretty.pricli.TerminalCommands.TerminalViewportType;

import javafx.scene.input.Clipboard;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParentCommand;

@Command(name = "paste", 
         aliases = { "p" },
         footer = "%nAliases: p",
         usageHelpAutoWidth = true, 
         
         description = "Paste the contents as emulator input")
public class Paste implements Callable<Integer> {
	final static ResourceBundle RESOURCES = ResourceBundle.getBundle(Paste.class.getName());

	@ParentCommand
	private TerminalCommands parent;
	
	@Option(names = { "-t", "--target" }, description = "Target of paste. When not specified, based on the current context.")
	private Optional<TerminalViewportType> target;
	
	@Option(names = { "-b", "--base64" }, description = "Text content is base64 encoded.")
	private boolean base64;
	
	@Parameters(index = "0", arity = "0..", description = "The text to paste. When not specified, the clipboard contents will be used.")
	private List<String> text = new ArrayList<>();

	@Override
	public Integer call() throws Exception {
		int pasted;
		if(text.isEmpty()) {
			pasted = parent.tty().clipboardToHost(parent.getTarget(target), Clipboard.getSystemClipboard());
		}
		else {
			var data = String.join(" ", text);
			if(base64) {
				data = new String(java.util.Base64.getDecoder().decode(data), "US-ASCII");
			}
			pasted =data.length(); 
			parent.tty().textToHost(parent.getTarget(target), data);
		}
		result(pasted, MessageFormat.format(RESOURCES.getString("pasted"), pasted));
		return 0;
	}
}
