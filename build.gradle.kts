plugins {
    java
    `maven-publish`
}

group = "dev.ferronatin"
version = "0.3.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Compilado contra a 1.21.1 para rodar em qualquer Paper 1.21+
    compileOnly("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("io.papermc.paper:paper-api:1.21.1-R0.1-SNAPSHOT")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release.set(21)
}

tasks.withType<Javadoc> {
    options.encoding = "UTF-8"
    (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:none", "-quiet")
}

tasks.test {
    useJUnitPlatform()
    // repassa -Ddje.* para os testes (ferramenta de conferência de modelos)
    System.getProperties().forEach { k, v -> if (k.toString().startsWith("dje.")) systemProperty(k.toString(), v) }
    outputs.upToDateWhen { false }
}

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    archiveFileName.set("DJE-${project.version}.jar")
}

// ./gradlew publishToMavenLocal  ->  os plugins da agência usam  compileOnly("dev.ferronatin:dje:0.2.0")
publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "dje"
            from(components["java"])
        }
    }
}
