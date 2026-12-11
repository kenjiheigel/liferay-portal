/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.jenkins.results.parser;

import java.util.Map;
import java.util.Properties;

import org.json.JSONArray;

import org.junit.After;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Kenji Heigel
 */
public class AsahTopLevelBuildTest
	extends com.liferay.jenkins.results.parser.Test {

	@After
	@Override
	public void tearDown() {
		super.tearDown();

		ReflectionTestUtil.setFieldValue(
			JenkinsResultsParserUtil.class, "_gitDirectoriesJSONArray", null);
		ReflectionTestUtil.setFieldValue(
			JenkinsResultsParserUtil.class, "_gitWorkingDirectoriesJSONArray",
			null);

		Map<String, WorkspaceGitRepository> workspaceGitRepositories =
			ReflectionTestUtil.getFieldValue(
				GitRepositoryFactory.class, "_workspaceGitRepositories");

		workspaceGitRepositories.clear();

		Map<String, Workspace> workspaces = ReflectionTestUtil.getFieldValue(
			WorkspaceFactory.class, "_workspaces");

		workspaces.clear();
	}

	@Test
	public void testGetWorkspace() {
		_testGetWorkspace(
			false, true, RandomTestUtil.randomSHA(),
			RandomTestUtil.randomString());
		_testGetWorkspace(
			true, false, RandomTestUtil.randomString(),
			RandomTestUtil.randomSHA());
	}

	private void _testGetWorkspace(
		boolean expectedSetBaseBranchSHA, boolean expectedSetSenderBranchSHA,
		String senderBranchSHA, String upstreamBranchSHA) {

		Properties properties = new Properties();

		properties.setProperty(
			"workspace.repository.dir.names", RandomTestUtil.randomString());

		JenkinsResultsParserUtil.setBuildProperties(properties);

		BuildDatabaseUtil.setBuildDatabase(Mockito.mock(BuildDatabase.class));

		ReflectionTestUtil.setFieldValue(
			JenkinsResultsParserUtil.class, "_gitDirectoriesJSONArray",
			new JSONArray());
		ReflectionTestUtil.setFieldValue(
			JenkinsResultsParserUtil.class, "_gitWorkingDirectoriesJSONArray",
			new JSONArray());

		WorkspaceGitRepository workspaceGitRepository = Mockito.mock(
			WorkspaceGitRepository.class);

		Mockito.doReturn(
			RandomTestUtil.randomString()
		).when(
			workspaceGitRepository
		).getDirectoryName();

		Mockito.doReturn(
			RandomTestUtil.randomString()
		).when(
			workspaceGitRepository
		).getName();

		Mockito.doReturn(
			RandomTestUtil.randomString()
		).when(
			workspaceGitRepository
		).getUpstreamBranchName();

		Map<String, WorkspaceGitRepository> workspaceGitRepositories =
			ReflectionTestUtil.getFieldValue(
				GitRepositoryFactory.class, "_workspaceGitRepositories");

		workspaceGitRepositories.put(
			"com-liferay-osb-asah-private", workspaceGitRepository);

		AsahTopLevelBuild asahTopLevelBuild = Mockito.mock(
			AsahTopLevelBuild.class);

		Mockito.doCallRealMethod(
		).when(
			asahTopLevelBuild
		).getBaseGitRepositoryName();

		Mockito.doReturn(
			"test-asah-acceptance-pullrequest"
		).when(
			asahTopLevelBuild
		).getJobName();

		String pullRequestNumber = RandomTestUtil.randomString();

		Mockito.doReturn(
			pullRequestNumber
		).when(
			asahTopLevelBuild
		).getParameterValue(
			"GITHUB_PULL_REQUEST_NUMBER"
		);

		String receiverUsername = RandomTestUtil.randomString();

		Mockito.doReturn(
			receiverUsername
		).when(
			asahTopLevelBuild
		).getParameterValue(
			"GITHUB_RECEIVER_USERNAME"
		);

		Mockito.doReturn(
			senderBranchSHA
		).when(
			asahTopLevelBuild
		).getParameterValue(
			"GITHUB_SENDER_BRANCH_SHA"
		);

		Mockito.doReturn(
			upstreamBranchSHA
		).when(
			asahTopLevelBuild
		).getParameterValue(
			"GITHUB_UPSTREAM_BRANCH_SHA"
		);

		Mockito.doCallRealMethod(
		).when(
			asahTopLevelBuild
		).getWorkspace();

		Workspace workspace = asahTopLevelBuild.getWorkspace();

		testEquals(DefaultWorkspace.class, workspace.getClass());

		Mockito.verify(
			workspaceGitRepository,
			getVerificationMode(expectedSetBaseBranchSHA)
		).setBaseBranchSHA(
			upstreamBranchSHA
		);

		Mockito.verify(
			workspaceGitRepository
		).setGitHubURL(
			JenkinsResultsParserUtil.combine(
				"https://github.com/", receiverUsername,
				"/com-liferay-osb-asah-private/pull/", pullRequestNumber)
		);

		Mockito.verify(
			workspaceGitRepository,
			getVerificationMode(expectedSetSenderBranchSHA)
		).setSenderBranchSHA(
			senderBranchSHA
		);

		Map<String, Workspace> workspaces = ReflectionTestUtil.getFieldValue(
			WorkspaceFactory.class, "_workspaces");

		workspaces.clear();
	}

}