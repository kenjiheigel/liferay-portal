/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.jenkins.results.parser;

/**
 * @author Kenji Heigel
 */
public class AsahTopLevelBuild
	extends DefaultTopLevelBuild implements WorkspaceBuild {

	public AsahTopLevelBuild(String buildURL, TopLevelBuild topLevelBuild) {
		super(buildURL, topLevelBuild);
	}

	@Override
	public String getBaseGitRepositoryName() {
		return "com-liferay-osb-asah-private";
	}

	@Override
	public String getBranchName() {
		return getParameterValue("GITHUB_UPSTREAM_BRANCH_NAME");
	}

	@Override
	public Workspace getWorkspace() {
		Workspace workspace = WorkspaceFactory.newWorkspace(
			getBaseGitRepositoryName(), getBranchName(), getJobName());

		WorkspaceGitRepository workspaceGitRepository =
			workspace.getPrimaryWorkspaceGitRepository();

		String upstreamBranchSHA = getParameterValue(
			"GITHUB_UPSTREAM_BRANCH_SHA");

		if (JenkinsResultsParserUtil.isSHA(upstreamBranchSHA)) {
			workspaceGitRepository.setBaseBranchSHA(upstreamBranchSHA);
		}

		workspaceGitRepository.setGitHubURL(
			JenkinsResultsParserUtil.combine(
				"https://github.com/",
				getParameterValue("GITHUB_RECEIVER_USERNAME"), "/",
				getBaseGitRepositoryName(), "/pull/",
				getParameterValue("GITHUB_PULL_REQUEST_NUMBER")));

		String senderBranchSHA = getParameterValue("GITHUB_SENDER_BRANCH_SHA");

		if (JenkinsResultsParserUtil.isSHA(senderBranchSHA)) {
			workspaceGitRepository.setSenderBranchSHA(senderBranchSHA);
		}

		return workspace;
	}

}