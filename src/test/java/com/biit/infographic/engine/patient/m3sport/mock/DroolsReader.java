package com.biit.infographic.engine.patient.m3sport.mock;

import java.io.FileNotFoundException;
import java.nio.charset.Charset;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import com.biit.form.entity.BaseCategory;
import com.biit.form.result.FormResult;
import com.biit.usermanager.entity.IUser;
import com.biit.usmo.persistence.entity.ExaminationResult;
import com.biit.usmo.persistence.entity.Patient;
import com.biit.usmo.persistence.entity.ReportGoal;
import com.biit.utils.file.FileReader;

public class DroolsReader implements com.biit.usmo.core.drools.IDroolsReader {
	private final static String RESOURCE = "FMS_DroolsResult.xml";

	@Override
	public HashMap<String, HashMap<Date, Double>> getKpiValueProgression(BaseCategory formulaCategory, Patient patient) {
		return null;
	}


	@Override
	public void clearCache(FormResult formResult, String patientId) {
	}



	@Override
	public String getResultsFromDrools(FormResult formResult, String patientId) {
		try {
			return FileReader.getResource(RESOURCE, Charset.defaultCharset());
		} catch (FileNotFoundException e) {
		}
		return null;
	}

	@Override
	public Set<String> getAllAvailableCorrectiveExercises(FormResult formContent, String examinationFileName, Long version) {
		return null;
	}

	@Override
	public Set<String> getRecommendedExercisesFromDrools(ExaminationResult result) {
		return null;
	}


	@Override
	public List<ReportGoal> getGoals(FormResult examinationFormResult, Patient patient, IUser<Long> user) {
		return null;
	}

}
