package com.biit.infographic.engine.patient.m3sport;

import java.io.FileNotFoundException;
import java.util.List;
import java.util.stream.Collectors;

import com.biit.form.entity.IQuestionWithAnswers;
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
			for (IQuestionWithAnswers question : questionsAnswers) {
				JsonObject json = new JsonObject();
				if (formWithQuestionLabels.getChild(question.getPathName()) != null) {
					json.addProperty("question", formWithQuestionLabels.getChild(question.getPathName()).getLabel());
					examinationResult.getFormResult().getChild(question.getPathName()).getLabel();
					json.addProperty("answer", question.getAnswers().stream().collect(Collectors.joining(" | ")));
					jsonArray.add(json);
				} else {
					InfographicEngineLogger.warning(ExaminationResultToInfographicsQuestionnaire.class.getName(),
							"Question '" + question.getPathName() + "' not found in '" + formWithQuestionLabels + "'.");
				}
			}
		}
		return gson.toJson(jsonArray);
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
