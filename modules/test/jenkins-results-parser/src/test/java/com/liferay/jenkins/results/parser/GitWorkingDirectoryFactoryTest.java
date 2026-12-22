/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.jenkins.results.parser;

import java.io.File;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import org.mockito.MockedConstruction;
import org.mockito.Mockito;

/**
 * @author Kenji Heigel
 */
public class GitWorkingDirectoryFactoryTest
	extends com.liferay.jenkins.results.parser.Test {

	@After
	@Override
	public void tearDown() {
		super.tearDown();

		_clearGitWorkingDirectories();
	}

	@Test
	public void testNewPortalGitWorkingDirectory() throws Exception {
		_testNewPortalGitWorkingDirectory(
			"liferay-portal", "liferay-portal", "liferay-portal",
			"liferay-portal-ee", "master");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal", "liferay-portal", "liferay-portal", null,
			"faro-v" + RandomTestUtil.randomString());
		_testNewPortalGitWorkingDirectory(
			"liferay-portal", "liferay-portal", null, "liferay-portal",
			"master");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-2025.q1.0", "liferay-portal-ee", null, null,
			"2025.q1.0");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-7.0.x", "liferay-portal-ee", null, null, "7.0.x");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-7.3.x", "liferay-portal-ee", "liferay-portal", null,
			"7.3.x");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-7.3.x", "liferay-portal-ee", null, null, "7.3.x");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-ee", "liferay-portal-ee", "liferay-portal-ee",
			"liferay-portal", "master");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-ee", "liferay-portal-ee", null, "liferay-portal-ee",
			"master");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-ee", "liferay-portal-ee", null, null,
			"release-2025.q1");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-ee-6.2.x", "liferay-portal-ee", null, null,
			"ee-6.2.x");
		_testNewPortalGitWorkingDirectory(
			"liferay-portal-master-private", "liferay-portal-ee", null, null,
			"master-private");
	}

	@Test
	public void testNewPortalGitWorkingDirectoryReusesCachedDirectory()
		throws Exception {

		_setBuildProperties(null, "master");

		File liferayPortalDir = temporaryFolder.newFolder("liferay-portal");

		File liferayPortalEEDir = temporaryFolder.newFolder(
			"liferay-portal-ee");

		List<List<?>> constructorArguments = new ArrayList<>();

		try (MockedConstruction<PortalGitWorkingDirectory>
				portalGitWorkingDirectoryMockedConstruction =
					Mockito.mockConstruction(
						PortalGitWorkingDirectory.class,
						(mock, context) -> constructorArguments.add(
							context.arguments()))) {

			PortalGitWorkingDirectory portalGitWorkingDirectory =
				GitWorkingDirectoryFactory.newPortalGitWorkingDirectory(
					"master", "liferay-portal");

			GitWorkingDirectoryFactory.newPortalGitWorkingDirectory(
				"master", "liferay-portal-ee");

			testSame(
				portalGitWorkingDirectory,
				GitWorkingDirectoryFactory.newPortalGitWorkingDirectory(
					"master", "liferay-portal"));
		}

		testEquals(
			Arrays.asList(
				Arrays.asList(
					"master",
					JenkinsResultsParserUtil.getCanonicalPath(liferayPortalDir),
					"liferay-portal"),
				Arrays.asList(
					"master",
					JenkinsResultsParserUtil.getCanonicalPath(
						liferayPortalEEDir),
					"liferay-portal-ee")),
			constructorArguments);
	}

	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	private void _clearGitWorkingDirectories() {
		Map<String, GitWorkingDirectory> gitWorkingDirectories =
			ReflectionTestUtil.getFieldValue(
				GitWorkingDirectoryFactory.class, "_gitWorkingDirectories");

		gitWorkingDirectories.clear();
	}

	private void _setBuildProperties(
		String portalRepositoryName, String upstreamBranchName) {

		Properties buildProperties = new Properties();

		File baseRepositoryDir = temporaryFolder.getRoot();

		buildProperties.setProperty(
			"base.repository.dir", baseRepositoryDir.getPath());

		if (portalRepositoryName != null) {
			buildProperties.setProperty(
				"portal.repository[" + upstreamBranchName + "]",
				portalRepositoryName);
		}

		JenkinsResultsParserUtil.setBuildProperties(buildProperties);
	}

	private void _testNewPortalGitWorkingDirectory(
			String expectedGitRepositoryDirName,
			String expectedGitRepositoryName, String gitRepositoryName,
			String portalRepositoryName, String upstreamBranchName)
		throws Exception {

		_setBuildProperties(portalRepositoryName, upstreamBranchName);

		File expectedGitRepositoryDir = new File(
			temporaryFolder.getRoot(), expectedGitRepositoryDirName);

		expectedGitRepositoryDir.mkdirs();

		List<List<?>> constructorArguments = new ArrayList<>();

		try (MockedConstruction<PortalGitWorkingDirectory>
				portalGitWorkingDirectoryMockedConstruction =
					Mockito.mockConstruction(
						PortalGitWorkingDirectory.class,
						(mock, context) -> constructorArguments.add(
							context.arguments()))) {

			PortalGitWorkingDirectory portalGitWorkingDirectory;

			if (gitRepositoryName == null) {
				portalGitWorkingDirectory =
					GitWorkingDirectoryFactory.newPortalGitWorkingDirectory(
						upstreamBranchName);
			}
			else {
				portalGitWorkingDirectory =
					GitWorkingDirectoryFactory.newPortalGitWorkingDirectory(
						upstreamBranchName, gitRepositoryName);
			}

			List<PortalGitWorkingDirectory> portalGitWorkingDirectories =
				portalGitWorkingDirectoryMockedConstruction.constructed();

			testSame(
				portalGitWorkingDirectories.get(0), portalGitWorkingDirectory);
		}

		testEquals(
			Arrays.asList(
				Arrays.asList(
					upstreamBranchName,
					JenkinsResultsParserUtil.getCanonicalPath(
						expectedGitRepositoryDir),
					expectedGitRepositoryName)),
			constructorArguments);

		_clearGitWorkingDirectories();
	}

}