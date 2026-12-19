package com.sshtools.pretty.pricli;

import org.jline.utils.AttributedString;

public class ResultData<T> {
	
	private final T data;
	private final Object message;

	private ResultData(T data) {
		this(data, String.valueOf(data));
	}
	
	private ResultData(T data, String message) {
		this.data = data;
		this.message = message;
	}
	
	private ResultData(T data, AttributedString message) {
		this.data = data;
		this.message = message;
	}
	
	public T data() {
		return data;
	}
	
	public Object message() {
		return message;
	}
	
	public String messageString() {
		return String.valueOf(message);
	}
	
	public AttributedString attributedMessage() {
		if(message instanceof AttributedString as) {
			return as;
		}
		return Styling.styled(messageString()).toAttributedString();
	}

	private final static ThreadLocal<Object> resultData = new ThreadLocal<>();
	
	public static <T> T result(T data) {
		resultData.set(new ResultData<T>(data));
		return data;
	}

	public static <T> T result(T data, AttributedString message) {
		resultData.set(new ResultData<T>(data, message));
		return data;
	}

	public static <T> T result(T data, String message) {
		resultData.set(new ResultData<T>(data, message));
		return data;
	}

	public static void resultMessage(AttributedString message) {
		resultData.set(new ResultData<>(message.toString(), message));
	}

	public static void resultMessage(String message) {
		resultData.set(new ResultData<>(message, message));
	}
	
	@SuppressWarnings("unchecked")
	public static <T> ResultData<T> get() {
		return (ResultData<T>)resultData.get();
	}
}
