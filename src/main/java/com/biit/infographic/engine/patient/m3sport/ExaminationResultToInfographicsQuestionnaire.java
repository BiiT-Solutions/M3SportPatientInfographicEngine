package com.biit.infographic.engine.patient.m3sport;

import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.biit.form.entity.IQuestionWithAnswers;
import com.biit.form.entity.TreeObject;
import com.biit.infographic.engine.logger.InfographicEngineLogger;
import com.biit.usermanager.entity.IGroup;
import com.biit.usmo.core.examinations.ExaminationFolderManager;
import com.biit.usmo.persistence.entity.ExaminationForm;
import com.biit.usmo.persistence.entity.ExaminationResult;
import com.biit.webforms.persistence.entity.Form;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public class ExaminationResultToInfographicsQuestionnaire {

	public static String getQuestionsAnswers(ExaminationResult examinationResult, IGroup<Long> organization) {
		List<IQuestionWithAnswers> questionsAnswers = examinationResult.getExaminationResultForm().getFormResult()
				.getQuestionsWithAnswers();
		Gson gson = new GsonBuilder().create();
		JsonArray jsonArray = new JsonArray();
		Form formWithQuestionLabels = loadForm(examinationResult.getExaminationForm(), organization);
		if (formWithQuestionLabels != null) {
			InfographicEngineLogger.debug(ExaminationResultToInfographicsQuestionnaire.class.getName(), "FormResult '"
					+ examinationResult.getExaminationForm() + "' from organization '" + organization + "' found!.");
			for (IQuestionWithAnswers question : questionsAnswers) {
				JsonObject json = new JsonObject();
				if (formWithQuestionLabels.getChild(question.getPathName()) != null) {
					InfographicEngineLogger.severe(ExaminationResultToInfographicsQuestionnaire.class.getName(),
							"Adding question '" + formWithQuestionLabels.getChild(question.getPathName()).getLabel()
									+ "' with answer '" + question.getAnswers() + "'");
					json.addProperty("question", formWithQuestionLabels.getChild(question.getPathName()).getLabel());
					examinationResult.getFormResult().getChild(question.getPathName()).getLabel();
					Set<String> translatedAnswers = getAnswersTranslations(question.getAnswers(), question.getPath(),
							formWithQuestionLabels);
					json.addProperty("answer", translatedAnswers.stream().collect(Collectors.joining(" | ")));
					jsonArray.add(json);
				} else {
					InfographicEngineLogger.warning(ExaminationResultToInfographicsQuestionnaire.class.getName(),
							"Question '" + question.getPathName() + "' not found in '" + formWithQuestionLabels + "'.");
				}
			}
		} else {
			InfographicEngineLogger.severe(ExaminationResultToInfographicsQuestionnaire.class.getName(),
					"FormResult '" + examinationResult.getExaminationForm() + "' from organization '" + organization
							+ "' not found!.");
		}
		return gson.toJson(jsonArray);
	}

	private static Set<String> getAnswersTranslations(Set<String> answers, List<String> questionDestinationPath,
			Form destinationForm) {
		// Search real answer if exists ignoring case:
		Set<String> convertedAnswers = new HashSet<>();
		for (String answer : answers) {
			List<String> answerPath = new ArrayList<>(questionDestinationPath);
			answerPath.add(answer);
			TreeObject realAnswer = destinationForm.getChild(answerPath, true);
			if (realAnswer != null) {
				convertedAnswers.add(realAnswer.getLabel());
				InfographicEngineLogger.warning(ExaminationResultToInfographicsQuestionnaire.class.getName(),
						"Answer '" + answer + "' converted to '" + realAnswer.getName() + "'.");
			} else {
				convertedAnswers.add(answer);
				InfographicEngineLogger.warning(ExaminationResultToInfographicsQuestionnaire.class.getName(),
						"Answer '" + answer + "' from Question '" + questionDestinationPath + "' label not found in '"
								+ destinationForm + "'.");
			}
		}
		return convertedAnswers;
	}

	public static Form loadForm(ExaminationForm examinationForm, IGroup<Long> organization) {
		try {
			String file = ExaminationFolderManager.getExaminationContent(examinationForm, organization);
			return Form.fromJson(file);
		} catch (FileNotFoundException e) {
			InfographicEngineLogger.errorMessage(ExaminationResultToInfographicsQuestionnaire.class.getName(), e);
			return null;
		}
	}
}
