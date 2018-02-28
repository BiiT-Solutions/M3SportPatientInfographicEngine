package com.biit.infographic.engine.patient.m3sport.exceptions;

import com.biit.infographic.engine.exceptions.ElementDoesNotExistsException;


public class InvalidAppointmentException extends ElementDoesNotExistsException {
	private static final long serialVersionUID = -6716813911508610859L;

	public InvalidAppointmentException(String message) {
		super(message);
	}
}
