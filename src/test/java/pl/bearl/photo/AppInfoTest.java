package pl.bearl.photo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AppInfoTest {

    @Test
    void java25IsSupported() {
        assertThat(AppInfo.isSupportedJava(Runtime.Version.parse("25"))).isTrue();
    }

    @Test
    void java21IsNotSupported() {
        assertThat(AppInfo.isSupportedJava(Runtime.Version.parse("21.0.5"))).isFalse();
    }

    @Test
    void testsRunOnSupportedJava() {
        assertThat(AppInfo.isSupportedJava(Runtime.version())).isTrue();
    }
}
