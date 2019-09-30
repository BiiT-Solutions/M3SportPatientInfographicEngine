package com.biit.infographic.engine.patient.m3sport.mock;

import java.util.HashSet;
import java.util.Set;

import com.biit.infographic.engine.patient.m3sport.definitions.ParameterName;
import com.biit.infographic.engine.patient.m3sport.definitions.ParameterType;
import com.biit.infographic.engine.types.Parameter;

public class M3SportParameterFactory {
	private final Set<Parameter> parameters;
	private static M3SportParameterFactory instance;

	private M3SportParameterFactory() {
		parameters = new HashSet<>();
		parameters.add(createParameter(ParameterName.TITLE, ParameterType.DROOLS, "text", "color"));
		parameters.add(createParameter(ParameterName.FMS, ParameterType.DROOLS, "Value", "Image"));
		parameters.add(createParameter(ParameterName.FMS_GOAL, ParameterType.GOAL, "Score", "Value"));
		parameters.add(createParameter(ParameterName.CONCLUSION, ParameterType.TEXT, ParameterName.CONCLUSION.name()));
		parameters.add(createParameter(ParameterName.APPOINTMENT_CONCLUSION, ParameterType.TEXT,
				ParameterName.APPOINTMENT_CONCLUSION.name()));
	}

	public static M3SportParameterFactory getInstance() {
		if (instance == null) {
			synchronized (M3SportParameterFactory.class) {
				if (instance == null) {
					instance = new M3SportParameterFactory();
				}
			}
		}
		return instance;
	}

	private Parameter createParameter(ParameterName name, ParameterType type, String... attributes) {
		Parameter parameter = new Parameter();
		parameter.setName(name.name());
		parameter.setType(type.name());
		for (String attribute : attributes) {
			parameter.getAttributes().put(attribute, "");
		}
		return parameter;
	}

	public Parameter getParameter(ParameterName parameterName) {
		for (Parameter parameter : parameters) {
			if (parameter.getName().equalsIgnoreCase(parameterName.name())) {
				return parameter;
			}
		}
		return null;
	}
}
