package com.sshtools.pretty.pricli.serial;

import serial.ffm.SerialPort;

public record ActiveSerialPort(String id, SerialPort port) {
}
