/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.jenkins.results.parser;

import java.util.Properties;

import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Kenji Heigel
 */
public class RootCauseAnalysisToolTopLevelBuildRunnerTest
	extends com.liferay.jenkins.results.parser.Test {

	@Test
	public void testValidateBuildParameterPortalBranchSHAs() {
		_testValidateBuildParameterPortalBranchSHAs(
			"PORTAL_BRANCH_SHAS should point to a liferay-portal GitHub URL",
			"liferay-portal-ee", "liferay-portal");
		_testValidateBuildParameterPortalBranchSHAs(
			"PORTAL_BRANCH_SHAS should point to a liferay-portal-ee GitHub URL",
			"liferay-portal", "liferay-portal-ee");
		_testValidateBuildParameterPortalBranchSHAs(
			null, "liferay-portal", "liferay-portal");
		_testValidateBuildParameterPortalBranchSHAs(
			null, "liferay-portal-ee", "liferay-portal-ee");
	}

	@Test
	public void testValidateBuildParameterPortalGitHubURL() {
		_testValidateBuildParameterPortalGitHubURL(
			"PORTAL_GITHUB_URL should point to a liferay-portal GitHub URL",
			"liferay-portal-ee", "liferay-portal");
		_testValidateBuildParameterPortalGitHubURL(
			"PORTAL_GITHUB_URL should point to a liferay-portal-ee GitHub URL",
			"liferay-portal", "liferay-portal-ee");
		_testValidateBuildParameterPortalGitHubURL(
			null, "liferay-portal", "liferay-portal");
		_testValidateBuildParameterPortalGitHubURL(
			null, "liferay-portal-ee", "liferay-portal-ee");
	}

	private RootCauseAnalysisToolTopLevelBuildRunner
		_newRootCauseAnalysisToolTopLevelBuildRunner(
			String buildParameterName, String buildParameterValue,
			String portalRepositoryName) {

		Properties buildProperties = new Properties();

		buildProperties.setProperty(
			"portal.repository[master]", portalRepositoryName);

		JenkinsResultsParserUtil.setBuildProperties(buildProperties);

		RootCauseAnalysisToolTopLevelBuildRunner
			rootCauseAnalysisToolTopLevelBuildRunner = Mockito.mock(
				RootCauseAnalysisToolTopLevelBuildRunner.class);

		Mockito.doReturn(
			"master"
		).when(
			rootCauseAnalysisToolTopLevelBuildRunner
		).getBuildParameter(
			"PORTAL_UPSTREAM_BRANCH_NAME"
		);

		Mockito.doReturn(
			buildParameterValue
		).when(
			rootCauseAnalysisToolTopLevelBuildRunner
		).getBuildParameter(
			buildParameterName
		);

		return rootCauseAnalysisToolTopLevelBuildRunner;
	}

	private void _testValidateBuildParameter(
		String expectedFailureMessage, String methodName,
		RootCauseAnalysisToolTopLevelBuildRunner
			rootCauseAnalysisToolTopLevelBuildRunner) {

		ReflectionTestUtil.invoke(
			rootCauseAnalysisToolTopLevelBuildRunner, methodName,
			new Class<?>[0]);

		if (expectedFailureMessage == null) {
			Mockito.verify(
				rootCauseAnalysisToolTopLevelBuildRunner, Mockito.never()
			).failBuildRunner(
				Mockito.anyString()
			);
		}
		else {
			Mockito.verify(
				rootCauseAnalysisToolTopLevelBuildRunner
			).failBuildRunner(
				expectedFailureMessage
			);
		}
	}

	private void _testValidateBuildParameterPortalBranchSHAs(
		String expectedFailureMessage, String gitRepositoryName,
		String portalRepositoryName) {

		RootCauseAnalysisToolTopLevelBuildRunner
			rootCauseAnalysisToolTopLevelBuildRunner =
				_newRootCauseAnalysisToolTopLevelBuildRunner(
					"PORTAL_BRANCH_SHAS",
					JenkinsResultsParserUtil.combine(
						"https://github.com/", RandomTestUtil.randomString(),
						"/", gitRepositoryName, "/compare/abcde...12345"),
					portalRepositoryName);

		Mockito.doReturn(
			"1"
		).when(
			rootCauseAnalysisToolTopLevelBuildRunner
		).getJobPropertyValue(
			"allowed.portal.branch.shas"
		);

		_testValidateBuildParameter(
			expectedFailureMessage, "_validateBuildParameterPortalBranchSHAs",
			rootCauseAnalysisToolTopLevelBuildRunner);
	}

	private void _testValidateBuildParameterPortalGitHubURL(
		String expectedFailureMessage, String gitRepositoryName,
		String portalRepositoryName) {

		_testValidateBuildParameter(
			expectedFailureMessage, "_validateBuildParameterPortalGitHubURL",
			_newRootCauseAnalysisToolTopLevelBuildRunner(
				"PORTAL_GITHUB_URL",
				JenkinsResultsParserUtil.combine(
					"https://github.com/", RandomTestUtil.randomString(), "/",
					gitRepositoryName, "/tree/", RandomTestUtil.randomString()),
				portalRepositoryName));
	}

}