package io.jenkins.plugins.mcp.skills;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.html.HtmlTextInput;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;

/** Drives the System page like an administrator: add a directory with the button, type a path, save. */
@WithJenkins
class ConfigPageTest {

    // The path reported from the Windows controller; on Linux CI it is not absolute, so use a Linux path there.
    private static final String PATH = java.io.File.separatorChar == '\\'
            ? "C:\\ProgramData\\Jenkins\\.jenkins\\skills"
            : "/var/jenkins_home/skills";

    private static int countPathInputs(HtmlPage page) {
        return page.getByXPath("//input[@name='_.path']").size();
    }

    private static String validationText(HtmlPage page) {
        StringBuilder sb = new StringBuilder();
        for (Object o : page.getByXPath("//div[contains(@class,'validation-error-area')]//div[@class='error' or @class='warning' or @class='ok']")) {
            sb.append("[").append(((HtmlElement) o).asNormalizedText()).append("]");
        }
        return sb.toString();
    }

    @Test
    void addingOneDirectoryOnTheSystemPageWorks(JenkinsRule j) throws Exception {
        try (JenkinsRule.WebClient wc = j.createWebClient()) {
            HtmlPage page = wc.goTo("manage/configure");
            HtmlForm form = page.getFormByName("config");

            HtmlElement add = page.getFirstByXPath("//button[normalize-space(.)='Add directory']");
            add.click();
            wc.waitForBackgroundJavaScript(2000);
            assertEquals(1, countPathInputs(page));

            List<HtmlTextInput> inputs = page.getByXPath("//input[@name='_.path']");
            HtmlTextInput input = inputs.get(inputs.size() - 1);
            // A new, empty row must not greet the administrator with an error.
            assertFalse(validationText(page).contains("Directory path"), validationText(page));
            input.focus();
            input.type(PATH);
            input.blur();
            wc.waitForBackgroundJavaScript(3000);
            // The path does not exist on the test controller: a warning, not an error, and saving still works.
            assertTrue(validationText(page).contains("does not exist on the Jenkins controller"), validationText(page));
            assertFalse(validationText(page).contains("must be absolute"), validationText(page));
            j.submit(form);
        }

        assertEquals(
                List.of(PATH),
                McpSkillsGlobalConfiguration.get().getDirectories().stream()
                        .map(SkillDirectory::getPath)
                        .toList());
    }

    @Test
    void submittingTheEmptyFormKeepsWorking(JenkinsRule j) throws Exception {
        j.configRoundtrip();
    }
}