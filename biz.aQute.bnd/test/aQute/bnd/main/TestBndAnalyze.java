package aQute.bnd.main;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import aQute.lib.json.JSONCodec;

public class TestBndAnalyze extends TestBndMainBase {

	private static final String ANALYZE = "analyze";

	@Test
	public void testListAnalyses() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze");

		expectOutputContains("bndruns");
	}

	@Test
	public void testAllBndrunsReferenceEverything() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "--verbose");

		String out = getSystemOutContent();
		// q/all.bndrun references printAndExit, p/fw.bndrun references the
		// framework
		assertThat(out).contains("q/all.bndrun", "p/fw.bndrun", "p/bnd.bnd")
			.contains("q/standalone.bndrun (standalone)")
			.doesNotContain("\n  p/generated/exported.bndrun")
			.doesNotContain("unreferenced-bundle")
			.contains("bndruns: 0 finding(s)");
		assertThat(getSystemErrContent()).doesNotContainIgnoringCase("error");
	}

	@Test
	public void testUnreferencedBundle() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "p/fw.bndrun");

		String out = getSystemOutContent();
		assertThat(out).contains("Local (1):")
			.containsPattern("INFO\\s+printAndExit\\s+unreferenced-bundle")
			.doesNotContain("org.apache.felix.framework")
			.contains("bndruns: 1 finding(s) (0 error, 0 warning, 1 info)");
		assertThat(getSystemErrContent()).doesNotContainIgnoringCase("error");
	}

	@Test
	public void testIgnore() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "--ignore", "print*", "p/fw.bndrun");

		assertThat(getSystemOutContent()).doesNotContain("printAndExit")
			.contains("bndruns: 0 finding(s)");
	}

	@Test
	public void testFailOn() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "--fail-on", "info", "p/fw.bndrun");

		expectErrorContains("1 finding(s) or error(s) with severity info or higher");
	}

	@Test
	public void testFailOnWarningIgnoresInfo() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "--fail-on", "warning", "p/fw.bndrun");

		assertThat(getSystemErrContent()).doesNotContain("with severity");
	}

	@SuppressWarnings("unchecked")
	@Test
	public void testJson() throws Exception {
		initTestDataAll();

		executeBndCmd(Paths.get(ANALYZE), "analyze", "bndruns", "--format", "json", "p/fw.bndrun");

		Map<String, Object> report = (Map<String, Object>) new JSONCodec().dec()
			.from(getSystemOutContent())
			.get();
		assertThat(report).containsEntry("analysis", "bndruns");
		assertThat((List<String>) report.get("inputs")).contains("p/fw.bndrun", "p/bnd.bnd");
		List<Map<String, Object>> findings = (List<Map<String, Object>>) report.get("findings");
		assertThat(findings).hasSize(1);
		assertThat(findings.get(0)).containsEntry("rule", "unreferenced-bundle")
			.containsEntry("severity", "info")
			.containsEntry("location", "Local")
			.containsEntry("element", "printAndExit");
	}
}
