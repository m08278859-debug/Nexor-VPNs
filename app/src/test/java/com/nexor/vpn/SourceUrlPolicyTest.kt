package com.nexor.vpn

import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class SourceUrlPolicyTest {
    @Test fun acceptsHttpsGitHubRawUrl() {
        assertNull(SourceUrlPolicy.validate("https://raw.githubusercontent.com/example/project/main/list.txt"))
    }
    @Test fun rejectsPlainHttp() {
        assertNotNull(SourceUrlPolicy.validate("http://raw.githubusercontent.com/example/project/main/list.txt"))
    }
    @Test fun rejectsUnrelatedHost() {
        assertNotNull(SourceUrlPolicy.validate("https://example.com/config.txt"))
    }
    @Test fun rejectsEmbeddedCredentials() {
        assertNotNull(SourceUrlPolicy.validate("https://user:pass@github.com/example/project"))
    }
}
