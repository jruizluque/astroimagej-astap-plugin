package ar.joaquin.aij.astap;

import org.junit.Test;

import java.io.IOException;
import java.net.HttpURLConnection;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PluginUpdateCheckerTest {
    @Test
    public void detectsNewerReleaseAndReturnsJarAssetUrl() throws Exception {
        String response = "{"
                + "\"tag_name\":\"v0.1.2\","
                + "\"assets\":["
                + "{\"name\":\"checksums.txt\",\"browser_download_url\":\"https://github.com/checksums\"},"
                + "{\"name\":\"astroimagej_astap_plugin.jar\","
                + "\"browser_download_url\":\"https://github.com/jruizluque/astroimagej-astap-plugin/releases/download/v0.1.2/astroimagej_astap_plugin.jar\"}"
                + "]}";

        PluginUpdateChecker.Result result =
                PluginUpdateChecker.parseResponse(HttpURLConnection.HTTP_OK, response, "0.1.1");

        assertEquals(PluginUpdateChecker.Status.UPDATE_AVAILABLE, result.status);
        assertTrue(result.downloadUrl.endsWith("/astroimagej_astap_plugin.jar"));
    }

    @Test
    public void reportsCurrentVersionWithoutRequiringReleaseAssets() throws Exception {
        PluginUpdateChecker.Result result = PluginUpdateChecker.parseResponse(
                HttpURLConnection.HTTP_OK, "{\"tag_name\":\"v0.1.1\",\"assets\":[]}", "0.1.1");

        assertEquals(PluginUpdateChecker.Status.CURRENT, result.status);
        assertNull(result.downloadUrl);
    }

    @Test
    public void reportsMissingRelease() throws Exception {
        PluginUpdateChecker.Result result =
                PluginUpdateChecker.parseResponse(HttpURLConnection.HTTP_NOT_FOUND, "", "0.1.1");

        assertEquals(PluginUpdateChecker.Status.NO_RELEASE, result.status);
    }

    @Test
    public void comparesNumericVersionParts() throws Exception {
        assertTrue(PluginUpdateChecker.compareVersions("v0.10.0", "0.9.9") > 0);
    }

    @Test(expected = IOException.class)
    public void rejectsNonGitHubAssetUrls() throws Exception {
        String response = "{\"tag_name\":\"v0.1.2\",\"assets\":["
                + "{\"name\":\"plugin.jar\",\"browser_download_url\":\"https://example.com/plugin.jar\"}]}";

        PluginUpdateChecker.parseResponse(HttpURLConnection.HTTP_OK, response, "0.1.1");
    }
}
