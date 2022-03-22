package com.biit.infographic.engine.patient.m3sport;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import com.biit.bean.loader.HotBean;
import com.biit.form.entity.TreeObject;
import com.biit.infographic.engine.datasource.IEngineDataSource;
import com.biit.infographic.engine.exceptions.ElementDoesNotExistsException;
import com.biit.infographic.engine.exceptions.InvalidParameterException;
import com.biit.infographic.engine.logger.InfographicEngineLogger;
import com.biit.infographic.engine.patient.m3sport.definitions.AttributeType;
import com.biit.infographic.engine.patient.m3sport.definitions.ParameterType;
import com.biit.infographic.engine.patient.m3sport.exceptions.InvalidAppointmentException;
import com.biit.infographic.engine.types.IInfographicEngineContext;
import com.biit.infographic.engine.types.IParameter;
import com.biit.infographic.engine.types.InfographicDefinition;
import com.biit.liferay.access.ArticleService;
import com.biit.liferay.access.exceptions.ArticleNotFoundException;
import com.biit.liferay.access.exceptions.NotConnectedToWebServiceException;
import com.biit.liferay.access.exceptions.WebServiceAccessError;
import com.biit.liferay.model.IArticle;
import com.biit.usermanager.security.exceptions.AuthenticationRequired;
import com.biit.usermanager.security.exceptions.UserManagementException;
import com.biit.usmo.core.drools.IDroolsReader;
import com.biit.usmo.core.report.IAnamneseReport;
import com.biit.usmo.core.security.ISecurityService;
import com.biit.usmo.logger.UsmoLogger;
import com.biit.usmo.persistence.dao.IExaminationFormDao;
import com.biit.usmo.persistence.dao.IExaminationResultDao;
import com.biit.usmo.persistence.dao.ILiferayMessageDao;
import com.biit.usmo.persistence.entity.Appointment;
import com.biit.usmo.persistence.entity.AppointmentStatus;
import com.biit.usmo.persistence.entity.ExaminationForm;
import com.biit.usmo.persistence.entity.ExaminationResult;
import com.biit.usmo.persistence.entity.LiferayMessage;
import com.biit.usmo.persistence.entity.ReportGoal;
import com.google.gson.GsonBuilder;

@Component
@HotBean(priority = 2)
@Qualifier("m3sport")
public class PatientEngineDataSource implements IEngineDataSource {
    private static final String DATE_FORMAT = "dd-MM-yyyy";
    private static final DecimalFormat DECIMAL_FORMAT_VALUES = new DecimalFormat("#.##", new DecimalFormatSymbols(Locale.ENGLISH));
    private static final DecimalFormat DECIMAL_FORMAT_GOALS = new DecimalFormat("#.#", new DecimalFormatSymbols(Locale.ENGLISH));

    @Inject
    private IDroolsReader droolsReader;

    @Inject
    private ISecurityService securityService;

    @Inject
    private IExaminationResultDao examinationResultDao;

    @Inject
    private IExaminationFormDao examinationFormDao;

    @Inject
    private ILiferayMessageDao liferayMessageDao;

    @Inject
    private IAnamneseReport anamneseReport;

    private ArticleService knowledgeBaseService;

    private ArticleService getKnoledgeBaseService() {
        if (knowledgeBaseService == null) {
            knowledgeBaseService = new ArticleService();
            knowledgeBaseService.serverConnection();
        }
        return knowledgeBaseService;
    }

    @Override
    public Map<InfographicDefinition, Set<IParameter>> getValues(Map<InfographicDefinition, Set<IParameter>> parameters, IInfographicEngineContext context)
            throws InvalidParameterException, ElementDoesNotExistsException {
        if (!(context instanceof Appointment)) {
            throw new InvalidParameterException("Parameter '" + context + "' must be an USMO appointment.");
        }

        Appointment appointment = (Appointment) context;
        if (!appointment.getStatus().isStatusPassed(AppointmentStatus.STARTED)) {
            throw new InvalidAppointmentException("Appointment '" + appointment + "' has not started or it is cancelled.");
        }

        Map<InfographicDefinition, Set<IParameter>> filledParams = new HashMap<>();
        for (InfographicDefinition infographicDefinition : parameters.keySet()) {
            if (infographicDefinition.getExaminationFormName() != null) {
                ExaminationForm examinationForm = examinationFormDao.get(appointment.getOrganizationId(), infographicDefinition.getExaminationFormName(),
                        infographicDefinition.getExaminationFormVersion());
                if (examinationForm != null) {
                    ExaminationResult examinationResult = examinationResultDao.getExaminationResult(appointment, examinationForm);
                    if (examinationResult == null) {
                        // Anamnese report?
                        examinationResult = anamneseReport.getAnamneseAsExaminationResult(appointment);
                        if (examinationResult != null) {
                            InfographicEngineLogger.info(getClass().toString(), String.format("Anamnese result '%s' found for '%s' ",
                                    examinationForm.getDisplayName(), infographicDefinition.getJsonFile()));
                        }
                    }
                    if (examinationResult != null) {
                        filledParams.put(infographicDefinition, parameters.get(infographicDefinition));

                        // Group parameters by type.
                        Map<ParameterType, Set<IParameter>> parametersByType = groupParametersByType(filledParams.get(infographicDefinition));

                        // Obtain parameters values.
                        setDroolsVariablesValues(examinationResult, appointment, parametersByType.get(ParameterType.DROOLS));

                        // Obtain goals.
                        setGoalsVariablesValues(examinationResult, appointment, parametersByType.get(ParameterType.GOAL));

                        // Obtain defined variables.
                        setUsmoTextsVariablesValues(examinationResult, appointment, parametersByType.get(ParameterType.TEXT));

                        // Obtain custom defined variables.
                        setUsmoCustomTextsVariablesValues(appointment, parametersByType.get(ParameterType.CUSTOM_TEXT),
                                infographicDefinition.getExaminationFormName());
                    } else {
                        InfographicEngineLogger.warning(getClass().toString(), String.format("Examination result '%s' not found for '%s' ",
                                examinationForm.getDisplayName(), infographicDefinition.getJsonFile()));

                    }
                } else {
                    InfographicEngineLogger.warning(getClass().toString(), "ExaminationForm '" + infographicDefinition.getExaminationFormName()
                            + "' with version '" + infographicDefinition.getExaminationFormVersion() + "' does not exists.");
                }
            } else {
                filledParams.put(infographicDefinition, parameters.get(infographicDefinition));
                Map<ParameterType, Set<IParameter>> parametersByType = groupParametersByType(filledParams.get(infographicDefinition));
                setUsmoGeneralInfoTextsVariablesValues(appointment, parametersByType.get(ParameterType.TEXT));
            }

        }
        InfographicEngineLogger.debug(getClass().toString(), "Filled params: '" + filledParams + "'.");
        return filledParams;
    }

    private void setUsmoTextsVariablesValues(ExaminationResult examinationResult, Appointment appointment, Set<IParameter> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return;
        }
        if (examinationResult.getReportContent() != null) {
            for (IParameter parameter : parameters) {
                for (String attribute : parameter.getAttributes().keySet()) {
                    String attributeValue = "";
                    if (attribute.equalsIgnoreCase(AttributeType.CONCLUSION.name())) {
                        attributeValue = new GsonBuilder().create().toJson(examinationResult.getReportContent().getConclusion());
                        InfographicEngineLogger.debug(getClass().toString(), "Conclusion for report found for '" + attribute + "' is '" + examinationResult.getReportContent().getConclusion() + "'.");
                    } else if (attribute.equalsIgnoreCase(AttributeType.APPOINTMENT_CONCLUSION.name())) {
                        attributeValue = new GsonBuilder().create().toJson(appointment.getConclusion());
                        InfographicEngineLogger.debug(getClass().toString(),
                                "Conclusion for appointment found for '" + attribute + "' is '" + appointment.getConclusion() + "'.");
                    } else if (attribute.equalsIgnoreCase(AttributeType.FORMRESULT.name())) {
                        try {
                            attributeValue = ExaminationResultToInfographicsQuestionnaire.getQuestionsAnswers(examinationResult,
                                    securityService.getOrganization(appointment.getOrganizationId()));
                            InfographicEngineLogger.debug(getClass().toString(),
                                    "Question answers found for '" + attribute + "' are '" + attributeValue + "'.");
                        } catch (UserManagementException e) {
                            InfographicEngineLogger.errorMessage(this.getClass().getName(), e);
                        }
                    } else if (attribute.equalsIgnoreCase(AttributeType.APPOINTMENT_START.name())) {
                        SimpleDateFormat format = new SimpleDateFormat(DATE_FORMAT);
                        attributeValue = format.format(new Date(appointment.getStartTime().getTime()));
                        InfographicEngineLogger.debug(getClass().toString(), String.format("Appointment date found for ' %s '.", parameter.getName()));
                    } else if (attribute.equalsIgnoreCase(AttributeType.DOCTOR_FIRST_NAME.name())) {
                        attributeValue = securityService.getUserById(appointment.getPhysiotherapistId()).getFirstName();
                    } else if (attribute.equalsIgnoreCase(AttributeType.DOCTOR_LAST_NAME.name())) {
                        attributeValue = securityService.getUserById(appointment.getPhysiotherapistId()).getLastName();
                    } else if (attribute.equalsIgnoreCase(AttributeType.PATIENT_FIRST_NAME.name())) {
                        attributeValue = appointment.getPatient().getFirstname();
                    } else if (attribute.equalsIgnoreCase(AttributeType.PATIENT_LAST_NAME.name())) {
                        attributeValue = appointment.getPatient().getLastname();
                    } else {
                        InfographicEngineLogger.warning(getClass().getName(), "Attribute '" + attribute + "' doesn't match any of the defined attributes.");
                        return;
                    }
                    parameter.getAttributes().put(attribute, attributeValue);
                }
                InfographicEngineLogger.debug(getClass().toString(), "Total attributes are '" + parameter.getAttributes() + "'.");
            }
        }
    }

    /**
     * Add to the parameters the CUSTOM_TEXT retrieved
     *
     * @param appointment       appointment to get values from.
     * @param parameters        requested parameters
     */
    private void setUsmoCustomTextsVariablesValues(Appointment appointment, Set<IParameter> parameters,
                                                   String infographicName) {
        if (parameters == null || parameters.isEmpty()) {
            return;
        }
        for (IParameter parameter : parameters) {
            for (String attribute : parameter.getAttributes().keySet()) {
                LiferayMessage liferayMessage = liferayMessageDao.getLiferayMessage(appointment.getOrganizationId(), appointment.getExaminationType(),
                        infographicName, parameter.getName(), attribute);
                if (liferayMessage != null) {
                    try {
                        IArticle<Long> article = getKnoledgeBaseService().getLatestArticle(liferayMessage.getLiferayArticleId());
                        String attributeValue = new GsonBuilder().create().toJson(article.getContent());
                        if (attributeValue == null || attributeValue.equalsIgnoreCase("null")) {
                            parameter.getAttributes().put(attribute, "");
                        } else {
                            parameter.getAttributes().put(attribute, replaceInvalidChars(attributeValue));
                        }
                        InfographicEngineLogger.debug(getClass().toString(),
                                "Custom text found for '" + parameter.getName() + "' is '" + parameter.getAttributes().get(attribute) + "'.");
                    } catch (NotConnectedToWebServiceException | IOException | AuthenticationRequired | WebServiceAccessError | ArticleNotFoundException e) {
                        UsmoLogger.severe(this.getClass().getName(), "No Liferay article found for Liferay Message '" + liferayMessage + "'.");
                        UsmoLogger.errorMessage(this.getClass().getName(), e);
                    }
                } else {
                    InfographicEngineLogger.warning(getClass().toString(),
                            "No message found for '" + infographicName + "' attribute '" + attribute + "'.");
                }
            }
        }
    }

    private String replaceInvalidChars(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\n", "").replace("\r", "");
    }

    private void setUsmoGeneralInfoTextsVariablesValues(Appointment appointment, Set<IParameter> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return;
        }
        for (IParameter parameter : parameters) {
            for (String attribute : parameter.getAttributes().keySet()) {
                String attributeValue;
                if (attribute.equalsIgnoreCase(AttributeType.APPOINTMENT_START.name())) {
                    SimpleDateFormat format = new SimpleDateFormat(DATE_FORMAT);
                    attributeValue = format.format(new Date(appointment.getStartTime().getTime()));
                    InfographicEngineLogger.debug(getClass().toString(), String.format("Appointment date found for ' %s '.", parameter.getName()));
                } else if (attribute.equalsIgnoreCase(AttributeType.DOCTOR_FIRST_NAME.name())) {
                    if (appointment.getPhysiotherapistId() != null) {
                        attributeValue = securityService.getUserById(appointment.getPhysiotherapistId()).getFirstName();
                    } else {
                        attributeValue = " ";
                    }
                } else if (attribute.equalsIgnoreCase(AttributeType.DOCTOR_LAST_NAME.name())) {
                    if (appointment.getPhysiotherapistId() != null) {
                        attributeValue = securityService.getUserById(appointment.getPhysiotherapistId()).getLastName();
                    } else {
                        attributeValue = " ";
                    }
                } else if (attribute.equalsIgnoreCase(AttributeType.PATIENT_FIRST_NAME.name())) {
                    attributeValue = appointment.getPatient().getFirstname();
                } else if (attribute.equalsIgnoreCase(AttributeType.PATIENT_LAST_NAME.name())) {
                    attributeValue = appointment.getPatient().getLastname();
                } else if (attribute.equalsIgnoreCase(AttributeType.ORGANIZATION_NAME.name())) {
                    try {
                        attributeValue = securityService.getOrganization(appointment.getOrganizationId()).getUniqueName().trim();
                    } catch (UserManagementException e) {
                        attributeValue = "M3Sport";
                        InfographicEngineLogger.severe(getClass().toString(), "Error connecting to liferay");
                    }
                } else if (attribute.equalsIgnoreCase(AttributeType.APPOINTMENT_CONCLUSION.name())) {
                    attributeValue = appointment.getConclusion();
                } else {
                    InfographicEngineLogger.warning(getClass().getName(), "Attribute '" + attribute + "' doesn't match any of the defined attributes.");
                    return;
                }
                // Json values with spaces must be between colons.
                if (attributeValue != null && attributeValue.contains(" ")) {
                    attributeValue = "\"" + attributeValue + "\"";
                } else if (attributeValue == null) {
                    attributeValue = "\"" + "" + "\"";
                }
                parameter.getAttributes().put(attribute, attributeValue);
            }
        }
    }

    private void setGoalsVariablesValues(ExaminationResult examinationResult, Appointment appointment,
                                         Set<IParameter> parameters) throws ElementDoesNotExistsException {
        if (parameters == null || parameters.isEmpty()) {
            return;
        }
        // Set the goal value/score obtained from drools.
        setDroolsVariablesValues(examinationResult, appointment, parameters);

        // Set user UI selections for desired values from database.
        setGoalsDesiredValue(examinationResult, parameters);
    }

    /**
     * Desired value of a goal is defined by a doctor using the UI. Obtain them from
     * database.
     *
     * @param examinationResult     examinationResult to search for.
     * @param parameters            requested parameters
     */
    private void setGoalsDesiredValue(ExaminationResult examinationResult, Set<IParameter> parameters) {
        if (examinationResult.getReportContent() != null) {
            for (IParameter parameter : parameters) {
                for (String attribute : parameter.getAttributes().keySet()) {
                    for (ReportGoal examinationGoal : examinationResult.getReportContent().getGoals()) {
                        if (parameter.getName().equalsIgnoreCase(examinationGoal.getName())
                                && examinationResult.getExaminationForm().getFileName().equalsIgnoreCase(examinationGoal.getFormName())) {
                            try {
                                DECIMAL_FORMAT_GOALS.setRoundingMode(RoundingMode.DOWN);
                                String value = DECIMAL_FORMAT_GOALS.format(Double.parseDouble(examinationGoal.getDesiredValue()));
                                String attributeValue = new GsonBuilder().create().toJson(value);
                                parameter.getAttributes().put(attribute, attributeValue);
                                InfographicEngineLogger.debug(getClass().toString(),
                                        "Desired value of goal '" + parameter.getName() + "' is '" + examinationGoal.getDesiredValue() + "'.");
                            } catch (IllegalArgumentException e) {
                                InfographicEngineLogger.debug(getClass().getName(), "Goal value '" + examinationGoal.getDesiredValue() + "' is not a number.");
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Search the form structure to find any variable value obtained when executing
     * the drools rules.
     *
     * @param examinationResult examinationResult to search for.
     * @param appointment       appointment to get values from.
     * @param parameters        requested parameters
     * @throws ElementDoesNotExistsException if not found.
     */
    private void setDroolsVariablesValues(ExaminationResult examinationResult, Appointment appointment, Set<IParameter> parameters)
            throws ElementDoesNotExistsException {
        if (examinationResult == null || examinationResult.getFormResult() == null || parameters == null || parameters.isEmpty()) {
            return;
        }
        // Get the XML from drools
        if (appointment == null || appointment.getPatient() == null) {
            throw new ElementDoesNotExistsException("Appointment without patient found");
        }

        String droolsAnswer = droolsReader.getResultsFromDrools(examinationResult.getFormResult(), appointment.getPatient().getComparationId());
        InfographicEngineLogger.debug(getClass().getName(),
                "Setting drools variables for examination '" + examinationResult.getFormResult().getLabel() + "'. Response from drools:\n " + droolsAnswer);
        if (droolsAnswer == null || droolsAnswer.length() == 0) {
            InfographicEngineLogger.errorMessage(getClass().getName(), "No response for:\n" + examinationResult.getFormResult().toJson());
        } else {
            try {
                DocumentBuilderFactory domFactory = DocumentBuilderFactory.newInstance();
                domFactory.setNamespaceAware(true);
                DocumentBuilder builder = domFactory.newDocumentBuilder();
                Document document = builder.parse(new ByteArrayInputStream(droolsAnswer.getBytes(StandardCharsets.UTF_8)));
                XPath xpathCompiler = XPathFactory.newInstance().newXPath();

                LinkedHashSet<TreeObject> formElements = new LinkedHashSet<>();
                // Allow to search on the form root too
                formElements.add(examinationResult.getFormResult());
                formElements.addAll(examinationResult.getFormResult().getAllChildrenInHierarchy());

                for (TreeObject formElement : formElements) {
                    for (IParameter parameter : parameters) {
                        // Search for any variable defined in the parameters
                        for (String attribute : parameter.getAttributes().keySet()) {
                            if (parameter.getName() != null
                                    && (parameter.getName().equalsIgnoreCase(formElement.getName()) || parameter.getName().equals(formElement.getPathName()))) {
                                String path = formElement.getXPath() + "/variables/" + attribute + "/text()";

                                // Search as a variable.
                                String value = getValue(path, document, xpathCompiler);
                                // Not a variable, maybe a question value.
                                if (value == null) {
                                    path = formElement.getXPath() + "/" + attribute + "/text()";
                                    value = getValue(path, document, xpathCompiler);
                                }
                                String attributeValue;
                                if (value != null && value.length() > 0) {
                                    attributeValue = new GsonBuilder().create().toJson(value.trim());
                                    InfographicEngineLogger.info(getClass().getName(), attribute + " " + attributeValue);
                                } else {
                                    attributeValue = "";
                                    InfographicEngineLogger.warning(getClass().getName(), attribute + " has empty value.");
                                }
                                parameter.getAttributes().put(attribute, attributeValue);
                            }
                        }
                    }
                }
            } catch (ParserConfigurationException | XPathExpressionException | IOException | SAXException e) {
                InfographicEngineLogger.errorMessage(this.getClass(), e);
            }
        }
    }

    private String getValue(String path, Document document, XPath xpathCompiler) throws XPathExpressionException {
        InfographicEngineLogger.debug(this.getClass().getName(), "Searching variable in '" + path + "'.");
        XPathExpression formulaExpression = xpathCompiler.compile(path);
        String value = (String) formulaExpression.evaluate(document, XPathConstants.STRING);

        if (value != null && value.length() > 0) {
            InfographicEngineLogger.debug(getClass().toString(), "Expression '" + path + "' has a value of '" + value.trim() + "'.");
            // If the value is a number, format it to X decimal position
            try {
                DECIMAL_FORMAT_VALUES.setRoundingMode(RoundingMode.DOWN);
                value = DECIMAL_FORMAT_VALUES.format(Double.parseDouble(value));
            } catch (IllegalArgumentException e) {
                InfographicEngineLogger.debug(getClass().getName(), "Value '" + value + "' is not a number.");
            }
            return value;
        }
        return null;
    }

    private Map<ParameterType, Set<IParameter>> groupParametersByType(Set<IParameter> parameters) throws InvalidParameterException {
        Map<ParameterType, Set<IParameter>> parametersByType = new HashMap<>();
        for (IParameter parameter : parameters) {
            if (parameter.getType().equalsIgnoreCase(ParameterType.DROOLS.name())) {
                parametersByType.computeIfAbsent(ParameterType.DROOLS, k -> new HashSet<>());
                parametersByType.get(ParameterType.DROOLS).add(parameter);
            } else if (parameter.getType().equalsIgnoreCase(ParameterType.GOAL.name())) {
                parametersByType.computeIfAbsent(ParameterType.GOAL, k -> new HashSet<>());
                parametersByType.get(ParameterType.GOAL).add(parameter);
            } else if (parameter.getType().equalsIgnoreCase(ParameterType.TEXT.name())) {
                parametersByType.computeIfAbsent(ParameterType.TEXT, k -> new HashSet<>());
                parametersByType.get(ParameterType.TEXT).add(parameter);
            } else if (parameter.getType().equalsIgnoreCase(ParameterType.CUSTOM_TEXT.name())) {
                parametersByType.computeIfAbsent(ParameterType.CUSTOM_TEXT, k -> new HashSet<>());
                parametersByType.get(ParameterType.CUSTOM_TEXT).add(parameter);
            } else {
                throw new InvalidParameterException("Parameter '" + parameter + "' has type '" + parameter.getType() + "' and it is not implemented!");
            }
        }
        return parametersByType;
    }
}
