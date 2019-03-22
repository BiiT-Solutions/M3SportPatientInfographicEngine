package com.biit.infographic.engine.patient.m3sport;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.mockito.InjectMocks;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import com.biit.infographic.engine.exceptions.ElementDoesNotExistsException;
import com.biit.infographic.engine.exceptions.InvalidParameterException;
import com.biit.infographic.engine.exceptions.ReportNotReady;
import com.biit.infographic.engine.patient.m3sport.M3SportPatientInfographicEngine;
import com.biit.infographic.engine.patient.m3sport.PatientEngineDataSource;
import com.biit.infographic.engine.patient.m3sport.definitions.AttributeType;
import com.biit.infographic.engine.patient.m3sport.definitions.ParameterName;
import com.biit.infographic.engine.patient.m3sport.exceptions.InvalidAppointmentException;
import com.biit.infographic.engine.patient.m3sport.mock.DroolsReader;
import com.biit.infographic.engine.patient.m3sport.mock.ExaminationFormDao;
import com.biit.infographic.engine.patient.m3sport.mock.ExaminationResultDao;
import com.biit.infographic.engine.patient.m3sport.mock.M3SportParameterFactory;
import com.biit.infographic.engine.types.IParameter;
import com.biit.infographic.engine.types.InfographicDefinition;
import com.biit.infographic.engine.types.Parameter;
import com.biit.usmo.persistence.entity.Appointment;
import com.biit.usmo.persistence.entity.AppointmentStatus;
import com.biit.usmo.persistence.entity.Patient;
import com.google.gson.GsonBuilder;

@Test(groups = "reportEngine")
public class ReportEngineTest {
	private final static String INFOGRAPHIC_JSON_FILE = "Infographic.json";
	private final static int INFOGRAPHIC_JSON_VERSION = 1;

	@Spy
	private DroolsReader droolsReader;

	@Spy
	private ExaminationResultDao examinationResultDao;

	@Spy
	private ExaminationFormDao examinationFormDao;

	@Spy
	@InjectMocks
	private PatientEngineDataSource datasource;

	@InjectMocks
	private M3SportPatientInfographicEngine orbisSportReportEngine;

	@BeforeMethod
	public void init() {
		MockitoAnnotations.initMocks(this);
	}

	private InfographicDefinition createInfographicDefinition() {
		InfographicDefinition infographicDefinition = new InfographicDefinition();
		infographicDefinition.setJsonFile(INFOGRAPHIC_JSON_FILE);
		infographicDefinition.setJsonVersion(INFOGRAPHIC_JSON_VERSION);
		infographicDefinition.setExaminationFormName(ExaminationFormDao.EXAMINATIONFORM_NAME);
		infographicDefinition.setExaminationFormVersion(ExaminationFormDao.EXAMINATIONFORM_VERSION);
		return infographicDefinition;
	}

	private Map<InfographicDefinition, Set<IParameter>> createParameters(InfographicDefinition infographicDefinition) {
		Map<InfographicDefinition, Set<IParameter>> parameters = new HashMap<>();

		parameters.put(infographicDefinition, new HashSet<IParameter>());

		Parameter title = M3SportParameterFactory.getInstance().getParameter(ParameterName.TITLE);
		parameters.get(infographicDefinition).add(title);

		Parameter fms = M3SportParameterFactory.getInstance().getParameter(ParameterName.FMS);
		parameters.get(infographicDefinition).add(fms);

		Parameter fmsGoal = M3SportParameterFactory.getInstance().getParameter(ParameterName.FMS_GOAL);
		parameters.get(infographicDefinition).add(fmsGoal);

		Parameter conclusion = M3SportParameterFactory.getInstance().getParameter(ParameterName.CONCLUSION);
		parameters.get(infographicDefinition).add(conclusion);

		return parameters;
	}

	private Map<InfographicDefinition, Set<IParameter>> createParameters() {
		Map<InfographicDefinition, Set<IParameter>> parameters = new HashMap<>();
		InfographicDefinition infographicDefinition = createInfographicDefinition();
		parameters.put(infographicDefinition, new HashSet<IParameter>());

		Parameter title = M3SportParameterFactory.getInstance().getParameter(ParameterName.TITLE);
		parameters.get(infographicDefinition).add(title);

		Parameter fms = M3SportParameterFactory.getInstance().getParameter(ParameterName.FMS);
		parameters.get(infographicDefinition).add(fms);

		return parameters;
	}

	private IParameter getParameter(ParameterName parameterName, Set<IParameter> parameters) {
		if (parameterName != null) {
			for (IParameter parameter : parameters) {
				if (parameter.getName() != null && parameter.getName().equalsIgnoreCase(parameterName.name())) {
					return parameter;
				}
			}
		}
		Assert.fail("Parameter '" + parameterName + "' does not exists!");
		return null;
	}

	@Test
	public void checkMockClasses() {
		Assert.assertNotNull(droolsReader);
		Assert.assertNotNull(examinationResultDao);
		Assert.assertNotNull(examinationFormDao);
		Assert.assertNotNull(orbisSportReportEngine);
	}

	@Test(dependsOnMethods = "checkMockClasses", expectedExceptions = { InvalidAppointmentException.class })
	public void onlyStartedAppointmentsAllowed() throws InvalidParameterException, ElementDoesNotExistsException, ReportNotReady {
		Map<InfographicDefinition, Set<IParameter>> parameters = createParameters();
		Appointment appointment = new Appointment();
		orbisSportReportEngine.getValues(parameters, appointment);
	}

	@Test(dependsOnMethods = "checkMockClasses")
	public void getDroolsValues() throws InvalidParameterException, ElementDoesNotExistsException, ReportNotReady {
		InfographicDefinition infographicDefinition = createInfographicDefinition();
		Map<InfographicDefinition, Set<IParameter>> parameters = createParameters(infographicDefinition);
		Appointment appointment = new Appointment();
		appointment.setStatus(AppointmentStatus.STARTED);
		appointment.setPatient(new Patient());

		Map<InfographicDefinition, Set<IParameter>> values = orbisSportReportEngine.getValues(parameters, appointment);

		Assert.assertTrue(values.size() == 1);
		Assert.assertEquals(values.keySet().iterator().next(), infographicDefinition);
		//For localre reasons, replace all decimal separators ',' by '.'
		Assert.assertEquals(getParameter(ParameterName.FMS, values.get(infographicDefinition)).getAttributes().get("Value"), new GsonBuilder().create().toJson("15"));
		Assert.assertEquals(getParameter(ParameterName.FMS, values.get(infographicDefinition)).getAttributes().get("Image"), new GsonBuilder().create().toJson("gauge.svg"));
	}

	@Test(dependsOnMethods = "checkMockClasses")
	public void getGoalsValues() throws InvalidParameterException, ElementDoesNotExistsException, ReportNotReady {
		InfographicDefinition infographicDefinition = createInfographicDefinition();
		Map<InfographicDefinition, Set<IParameter>> parameters = createParameters(infographicDefinition);
		Appointment appointment = new Appointment();
		appointment.setStatus(AppointmentStatus.STARTED);
		appointment.setPatient(new Patient());

		Map<InfographicDefinition, Set<IParameter>> values = orbisSportReportEngine.getValues(parameters, appointment);

		Assert.assertTrue(values.size() == 1);
		Assert.assertEquals(values.keySet().iterator().next(), infographicDefinition);
		Assert.assertEquals(getParameter(ParameterName.FMS_GOAL, values.get(infographicDefinition)).getAttributes().get("Score"), new GsonBuilder().create().toJson("5"));
	}

	@Test(dependsOnMethods = "checkMockClasses")
	public void getConclusionValues() throws InvalidParameterException, ElementDoesNotExistsException, ReportNotReady {
		InfographicDefinition infographicDefinition = createInfographicDefinition();
		Map<InfographicDefinition, Set<IParameter>> parameters = createParameters(infographicDefinition);

		Appointment appointment = new Appointment();
		appointment.setStatus(AppointmentStatus.STARTED);
		appointment.setPatient(new Patient());

		Map<InfographicDefinition, Set<IParameter>> values = orbisSportReportEngine.getValues(parameters, appointment);
		Assert.assertTrue(values.size() == 1);
		Assert.assertEquals(values.keySet().iterator().next(), infographicDefinition);
		Assert.assertEquals(getParameter(ParameterName.CONCLUSION, values.get(infographicDefinition)).getAttributes().get(AttributeType.CONCLUSION.name()),
				new GsonBuilder().create().toJson(ExaminationResultDao.REPORT_CONCLUSION));
	}
}
