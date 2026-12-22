package com.sshtools.pretty.pricli;

import java.util.List;

import org.jline.console.ArgDesc;
import org.jline.utils.AttributedString;

public class PricliArgDesc extends ArgDesc {
	
	private final Class<?> type;
	private final boolean required;

	public PricliArgDesc(String name, List<AttributedString> description, Class<?> type, boolean required) {
		super(name, description);
		this.type = type;
		this.required = required;
	}

	public PricliArgDesc(String name, Class<?> type) {
		super(name);
		this.type = type;
		this.required = false;
	}
	
	public boolean required() {
		return required;
	}

	public Class<?> type() {
		return type;
	}
}
