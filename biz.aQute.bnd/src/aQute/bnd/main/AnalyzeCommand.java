package aQute.bnd.main;

import java.io.File;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import aQute.bnd.build.Workspace;
import aQute.bnd.main.bnd.HandledProjectWorkspaceOptions;
import aQute.bnd.main.bnd.ProjectWorkspaceOptions;
import aQute.bnd.osgi.Processor;
import aQute.bnd.service.RepositoryPlugin;
import aQute.configurable.Config;
import aQute.lib.getopt.Arguments;
import aQute.lib.getopt.Description;
import aQute.lib.getopt.Options;
import aQute.lib.json.JSONCodec;
import aQute.libg.glob.Glob;
import biz.aQute.resolve.analysis.BndRunAnalyzer;

/**
 * Analyses of a bnd workspace which look for anomalies, bad practices or
 * optimization potential. Each analysis is a sub command, e.g.
 * {@code bnd analyze bndruns}.
 */
@Description("Analyze a bnd workspace or its projects for anomalies, bad practices or optimization potential")
public class AnalyzeCommand extends Processor {

	static final String	UNREFERENCED_BUNDLE	= "unreferenced-bundle";
	static final String	GENERATED			= "generated";

	@Description("Analyze a bnd workspace or its projects for anomalies, bad practices or optimization potential")
	public interface AnalyzeOptions extends Options {}

	public enum Severity {
		info,
		warning,
		error;

		boolean isAtLeast(Severity other) {
			return compareTo(other) >= 0;
		}
	}

	public enum Format {
		text,
		json
	}

	/**
	 * A single finding of an analysis. Public fields for JSON encoding.
	 */
	public static class Finding {
		/** The name of the analysis, e.g. {@code bndruns} */
		public String	analysis;
		/** The id of the rule which produced the finding */
		public String	rule;
		/** One of {@code info}, {@code warning}, {@code error} */
		public String	severity;
		/** A human readable message */
		public String	message;
		/** Where the finding was found, e.g. a file or a repository */
		public String	location;
		/** The affected element, e.g. a bundle symbolic name */
		public String	element;
		/** An optional hint how to fix the finding */
		public String	hint;

		Severity severity() {
			return Severity.valueOf(severity);
		}
	}

	/**
	 * The result of an analysis. Public fields for JSON encoding.
	 */
	public static class Report {
		public String		analysis;
		public List<String>	inputs		= new ArrayList<>();
		public List<String>	skipped		= new ArrayList<>();
		public List<Finding>	findings	= new ArrayList<>();
		public List<String>	errors		= new ArrayList<>();
	}

	interface CommonOptions extends ProjectWorkspaceOptions {
		@Description("Output format: text (default) or json")
		Format format(Format deflt);

		@Config(id = "fail-on", description = "Fail (non-zero exit code) if there is a finding with at least this severity: info, warning or error. Errors while analyzing count as 'error'.")
		Severity failOn();
	}

	private final bnd bnd;

	public AnalyzeCommand(bnd bnd) {
		super(bnd);
		this.bnd = bnd;
		getSettings(bnd);
	}

	@Description("List bundles in the repositories of the workspace which are not referenced by any .bndrun file (-runfw, -runbundles, -runpath) or project (-buildpath, -testpath, -runpath, ${repo;...}) of the workspace. "
		+ "Without arguments all **/*.bndrun files of the workspace (or project) are analyzed. Files in 'generated' folders are excluded.")
	@Arguments(arg = {
		"[bndrun-glob...]"
	})
	interface BndrunsOptions extends CommonOptions {
		@Description("Ignore bundles whose Bundle-SymbolicName matches the glob. Can be repeated.")
		String[] ignore();
	}

	@Description("List bundles in the repositories of the workspace which are not referenced by any .bndrun file or project of the workspace")
	public void _bndruns(BndrunsOptions options) throws Exception {
		Report report = new Report();
		report.analysis = "bndruns";

		HandledProjectWorkspaceOptions hwpo = bnd.handleOptions(options, aQute.bnd.main.bnd.BNDRUN_ALL);
		Workspace ws = hwpo.workspace();
		if (ws == null || ws.isDefaultWorkspace()) {
			error("Not in a workspace");
			return;
		}

		List<File> bndruns = new ArrayList<>();
		for (File f : hwpo.files()) {
			if (isGenerated(ws, f)) {
				continue;
			}
			bndruns.add(f);
		}

		List<RepositoryPlugin> repos = BndRunAnalyzer.listRepositories(ws);
		BndRunAnalyzer.Result result = new BndRunAnalyzer().analyze(ws, bndruns, repos);

		result.bndruns()
			.forEach(f -> report.inputs.add(relative(ws, f)));
		ws.getAllProjects()
			.forEach(p -> report.inputs.add(relative(ws, p.getPropertiesFile())));
		result.skipped()
			.forEach(f -> report.skipped.add(relative(ws, f) + " (standalone)"));
		report.errors.addAll(result.errors());

		List<Glob> ignores = new ArrayList<>();
		if (options.ignore() != null) {
			for (String ignore : options.ignore()) {
				ignores.add(new Glob(ignore));
			}
		}

		for (Map.Entry<String, Collection<String>> entry : result.bsnsPerRepo()
			.entrySet()) {
			String repo = entry.getKey();
			for (String bsn : entry.getValue()) {
				if (ignores.stream()
					.anyMatch(g -> g.matches(bsn))) {
					continue;
				}
				Finding finding = new Finding();
				finding.analysis = report.analysis;
				finding.rule = UNREFERENCED_BUNDLE;
				finding.severity = Severity.info.name();
				finding.location = repo;
				finding.element = bsn;
				finding.message = String.format("Bundle '%s' in repository '%s' is not referenced in the workspace",
					bsn, repo);
				finding.hint = "Remove the bundle from the repository if it is no longer needed";
				report.findings.add(finding);
			}
		}

		output(options, report);
	}

	private void output(CommonOptions options, Report report) throws Exception {
		if (options.format(Format.text) == Format.json) {
			new JSONCodec().enc()
				.indent("  ")
				.writeDefaults()
				.to((OutputStream) bnd.out)
				.put(report)
				.flush();
			bnd.out.println();
		} else {
			printText(options, report);
		}

		for (String error : report.errors) {
			warning("%s: %s", report.analysis, error);
		}

		Severity failOn = options.failOn();
		if (failOn != null) {
			long failing = report.findings.stream()
				.filter(f -> f.severity()
					.isAtLeast(failOn))
				.count();
			if (!report.errors.isEmpty() && Severity.error.isAtLeast(failOn)) {
				failing += report.errors.size();
			}
			if (failing > 0) {
				error("%s: %s finding(s) or error(s) with severity %s or higher", report.analysis, failing, failOn);
			}
		}
	}

	private void printText(CommonOptions options, Report report) {
		if (options.verbose()) {
			bnd.out.println("Analyzed inputs:");
			report.inputs.forEach(i -> bnd.out.println("  " + i));
			if (!report.skipped.isEmpty()) {
				bnd.out.println("Skipped inputs:");
				report.skipped.forEach(i -> bnd.out.println("  " + i));
			}
			bnd.out.println();
		}

		String currentLocation = null;
		for (Finding f : report.findings) {
			if (!f.location.equals(currentLocation)) {
				currentLocation = f.location;
				long count = report.findings.stream()
					.filter(x -> x.location.equals(f.location))
					.count();
				bnd.out.printf("%s (%d):%n", f.location, count);
			}
			bnd.out.printf("  %-8s %-40s %s%n", f.severity.toUpperCase(Locale.ROOT), f.element, f.rule);
			if (options.verbose()) {
				bnd.out.printf("           %s%n", f.message);
				if (f.hint != null)
					bnd.out.printf("           hint: %s%n", f.hint);
			}
		}

		if (!report.errors.isEmpty()) {
			bnd.out.println("Errors:");
			report.errors.forEach(e -> bnd.out.println("  " + e));
		}

		long infos = count(report, Severity.info);
		long warnings = count(report, Severity.warning);
		long errors = count(report, Severity.error);
		bnd.out.printf("%s: %d finding(s) (%d error, %d warning, %d info), %d input(s) analyzed, %d skipped, %d error(s)%n",
			report.analysis, report.findings.size(), errors, warnings, infos, report.inputs.size(),
			report.skipped.size(), report.errors.size());
	}

	private static long count(Report report, Severity severity) {
		return report.findings.stream()
			.filter(f -> f.severity() == severity)
			.count();
	}

	/**
	 * Files in a {@code generated} folder (the default bnd target dir) are
	 * build output and not analyzed.
	 */
	static boolean isGenerated(Workspace ws, File file) {
		File base = ws.getBase();
		for (File dir = file.getParentFile(); dir != null && !dir.equals(base); dir = dir.getParentFile()) {
			if (GENERATED.equals(dir.getName())) {
				return true;
			}
		}
		return false;
	}

	private static String relative(Workspace ws, File file) {
		try {
			return ws.getBase()
				.toPath()
				.relativize(file.toPath())
				.toString()
				.replace(File.separatorChar, '/');
		} catch (IllegalArgumentException e) {
			return file.getPath();
		}
	}
}
