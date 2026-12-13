plugins { kotlin("jvm") version "2.0.21" }
repositories { mavenCentral() }
dependencies {
 testImplementation("io.cucumber:cucumber-java:7.20.1")
 testImplementation("io.cucumber:cucumber-junit-platform-engine:7.20.1")
 testImplementation("org.junit.platform:junit-platform-suite:1.11.3")
 testImplementation(kotlin("test-junit5"))
 testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.3")
}
kotlin { jvmToolchain(17) }
tasks.test { useJUnitPlatform() }

apply(plugin = "application")
configure<org.gradle.api.plugins.JavaApplication> { mainClass.set("ca.sentiercairn.infrastructure.ServerKt") }
dependencies {
 implementation("org.springframework.boot:spring-boot-starter-web:3.3.5")
 implementation(kotlin("reflect"))
 implementation("org.springframework.security:spring-security-crypto:6.3.4")
 implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.17.2")
 implementation("org.xerial:sqlite-jdbc:3.46.1.3")
 implementation("org.springframework.boot:spring-boot-starter-mail:3.3.5")
}
