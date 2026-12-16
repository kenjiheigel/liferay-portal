/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.jenkins.results.parser;

import java.io.File;
import java.io.IOException;

import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * @author Kenji Heigel
 */
public class AsahTopLevelBuildRunner extends BaseBuildRunner<BuildData> {

	@Override
	public Workspace getWorkspace() {
		if (_workspace != null) {
			return _workspace;
		}

		BuildData buildData = getBuildData();

		_workspace = WorkspaceFactory.newWorkspace(
			"com-liferay-osb-asah-private",
			buildData.getBuildParameter("GITHUB_UPSTREAM_BRANCH_NAME"),
			buildData.getJobName());

		WorkspaceGitRepository workspaceGitRepository =
			_workspace.getPrimaryWorkspaceGitRepository();

		String upstreamBranchSHA = buildData.getBuildParameter(
			"GITHUB_UPSTREAM_BRANCH_SHA");

		if (JenkinsResultsParserUtil.isSHA(upstreamBranchSHA)) {
			workspaceGitRepository.setBaseBranchSHA(upstreamBranchSHA);
		}

		workspaceGitRepository.setGitHubURL(_getPullRequestURL());

		String senderBranchSHA = buildData.getBuildParameter(
			"GITHUB_SENDER_BRANCH_SHA");

		if (JenkinsResultsParserUtil.isSHA(senderBranchSHA)) {
			workspaceGitRepository.setSenderBranchSHA(senderBranchSHA);
		}

		return _workspace;
	}

	@Override
	public void run() {
		super.run();

		PullRequest pullRequest = PullRequestFactory.newPullRequest(
			_getPullRequestURL());

		BuildData buildData = getBuildData();

		pullRequest.addComment(
			JenkinsResultsParserUtil.combine(
				"<h1>Build started.</h1><p>For more details click <a href=\"",
				buildData.getBuildURL(), "\">here</a>.</p>"));

		String result = "failed";

		_startServices();

		if (_runTests()) {
			result = "passed";
		}

		_copyTestResults();

		pullRequest.addComment(
			JenkinsResultsParserUtil.combine(
				"<h1>Build ", result,
				".</h1><p>For more details click <a href=\"",
				buildData.getBuildURL(), "\">here</a>.</p>"));

		if (result.equals("failed")) {
			throw new RuntimeException("Build failed");
		}
	}

	@Override
	public void tearDown() {
		try {
			_stopServices();
		}
		finally {
			super.tearDown();
		}
	}

	protected AsahTopLevelBuildRunner(BuildData buildData) {
		super(buildData);
	}

	@Override
	protected void updateBuildDescription() {
		BuildData buildData = getBuildData();

		buildData.setBuildDescription(
			JenkinsResultsParserUtil.combine(
				"<strong>",
				buildData.getBuildParameter("GITHUB_RECEIVER_USERNAME"),
				"</strong> - <a href=\"", _getPullRequestURL(), "\">PR#",
				buildData.getBuildParameter("GITHUB_PULL_REQUEST_NUMBER"),
				"</a>"));

		super.updateBuildDescription();
	}

	private void _copyTestResults() {
		Workspace workspace = getWorkspace();

		WorkspaceGitRepository workspaceGitRepository =
			workspace.getPrimaryWorkspaceGitRepository();

		BuildData buildData = getBuildData();

		File testResultsDir = new File(
			buildData.getWorkspaceDir(), "test-results");

		for (File file :
				JenkinsResultsParserUtil.findFiles(
					workspaceGitRepository.getDirectory(), "TEST-.*\\.xml")) {

			String filePath = file.getPath();

			if (!filePath.contains("/build/test-results/")) {
				continue;
			}

			try {
				JenkinsResultsParserUtil.copy(
					file, new File(testResultsDir, file.getName()));
			}
			catch (IOException ioException) {
				throw new RuntimeException(ioException);
			}
		}
	}

	private String _getPullRequestURL() {
		BuildData buildData = getBuildData();

		return JenkinsResultsParserUtil.combine(
			"https://github.com/",
			buildData.getBuildParameter("GITHUB_RECEIVER_USERNAME"),
			"/com-liferay-osb-asah-private/pull/",
			buildData.getBuildParameter("GITHUB_PULL_REQUEST_NUMBER"));
	}

	private boolean _runTests() {
		ProcessBuilder processBuilder = new ProcessBuilder(
			"./gradlew", "--no-daemon", "--stacktrace", "test",
			"testIntegration", "jacocoTestCoverageVerification", "--continue");

		Workspace workspace = getWorkspace();

		WorkspaceGitRepository workspaceGitRepository =
			workspace.getPrimaryWorkspaceGitRepository();

		processBuilder.directory(workspaceGitRepository.getDirectory());

		Map<String, String> environment = processBuilder.environment();

		try {
			environment.put(
				"JAVA_HOME",
				JenkinsResultsParserUtil.getBuildProperty(
					"java.jdk.default.compile"));
			environment.put(
				"REPOSITORY_PRIVATE_PASSWORD",
				JenkinsResultsParserUtil.getBuildProperty(
					"private.property", "build.repository.private.password"));
			environment.put(
				"REPOSITORY_PRIVATE_USERNAME",
				JenkinsResultsParserUtil.getBuildProperty(
					"private.property", "build.repository.private.username"));

			processBuilder.inheritIO();

			Process process = processBuilder.start();

			if (process.waitFor() == 0) {
				return true;
			}

			return false;
		}
		catch (InterruptedException | IOException exception) {
			throw new RuntimeException(exception);
		}
	}

	private void _startServices() {
		Workspace workspace = getWorkspace();

		WorkspaceGitRepository workspaceGitRepository =
			workspace.getPrimaryWorkspaceGitRepository();

		File repositoryDir = workspaceGitRepository.getDirectory();

		String networkName = Environment.get("LIFERAY_DOCKER_NETWORK_NAME");

		try {
			File dockerComposeFile = new File(
				repositoryDir, "docker-compose.integration-test.yml");

			String dockerComposeContent = JenkinsResultsParserUtil.read(
				dockerComposeFile);

			JenkinsResultsParserUtil.write(
				dockerComposeFile,
				JenkinsResultsParserUtil.combine(
					dockerComposeContent.replace(
						"mem_limit: 4g", "mem_limit: 6g"),
					"\nnetworks:\n    default:\n        external:\n",
					"            name: ", networkName, "\n"));

			Process process = JenkinsResultsParserUtil.executeBashCommands(
				repositoryDir,
				JenkinsResultsParserUtil.combine(
					"docker inspect ", networkName,
					" -f '{{range .NetworkSettings.Networks}}{{.Gateway}}",
					"{{end}}'"));

			String gatewayIPAddress = JenkinsResultsParserUtil.readInputStream(
				process.getInputStream());

			gatewayIPAddress = gatewayIPAddress.replace(
				"Finished executing Bash commands.", "");

			gatewayIPAddress = gatewayIPAddress.trim();

			File buildExtGradleFile = new File(
				repositoryDir, "build-ext.gradle");

			String buildExtGradleContent = JenkinsResultsParserUtil.read(
				buildExtGradleFile);

			buildExtGradleContent = buildExtGradleContent.replace(
				"127.0.0.1", gatewayIPAddress);

			JenkinsResultsParserUtil.write(
				buildExtGradleFile,
				buildExtGradleContent.replace(
					"doFirst {",
					JenkinsResultsParserUtil.combine(
						"doFirst {\n\t\t\tenvironment ",
						"\"OSB_ASAH_BIG_QUERY_URL\", \"http://",
						gatewayIPAddress, ":9050\"\n\t\t\t",
						"environment \"POSTGRESQL_SERVER_IP\", \"",
						gatewayIPAddress, "\"\n\t\t\tenvironment.remove(",
						"\"GOOGLE_APPLICATION_CREDENTIALS\")")));

			JenkinsResultsParserUtil.pullDockerImageDependencies(
				repositoryDir, new String[] {"liferay/dxp.*"},
				JenkinsResultsParserUtil.getBuildProperty(
					"portal.test.properties", "analytics.cloud.ecr.registry"));

			process = JenkinsResultsParserUtil.executeBashCommands(
				repositoryDir,
				"docker compose -f docker-compose.integration-test.yml up -d",
				"docker ps");

			System.out.println(
				JenkinsResultsParserUtil.readInputStream(
					process.getInputStream()));
			System.out.println(
				JenkinsResultsParserUtil.readInputStream(
					process.getErrorStream()));

			if (process.exitValue() != 0) {
				throw new RuntimeException(
					"Unable to start the Docker Compose services");
			}
		}
		catch (IOException | TimeoutException exception) {
			throw new RuntimeException(exception);
		}
	}

	private void _stopServices() {
		Workspace workspace = getWorkspace();

		WorkspaceGitRepository workspaceGitRepository =
			workspace.getPrimaryWorkspaceGitRepository();

		try {
			JenkinsResultsParserUtil.executeBashCommands(
				false, workspaceGitRepository.getDirectory(), 1000 * 60 * 10,
				JenkinsResultsParserUtil.combine(
					"docker compose -f docker-compose.integration-test.yml ",
					"down --volumes"));
		}
		catch (IOException | TimeoutException exception) {
			exception.printStackTrace();
		}
	}

	private Workspace _workspace;

}