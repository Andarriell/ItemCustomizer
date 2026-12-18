// Recompiler le plugin : ./gradlew build  (ou gradlew.bat build sous Windows) — le .jar sort dans build/libs/
plugins { java }

group = "fr.andariell"
version = "0.34.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    // API de TheBrewingProject, pour l'intégration facultative. Dépôt limité à ce groupe : il ne peut pas fournir
    // (ni remplacer) une autre dépendance.
    maven("https://repo.breweryteam.dev/releases") {
        content { includeGroup("dev.jsinco.brewery") }
    }
}

dependencies {
    // Version figée : deux compilations donnent le même résultat (pas de "+" dynamique).
    compileOnly("io.papermc.paper:paper-api:26.2.build.135-stable")
    // Fournie par le serveur : sert à ajouter les cadres d'infobulle aux items envoyés (pack/PacketItems).
    compileOnly("io.netty:netty-transport:4.2.15.Final")
    // Intégration facultative (softdepend) : rien n'est embarqué, le plugin démarre sans TheBrewingProject.
    compileOnly("dev.jsinco.brewery:thebrewingproject-bukkit:3.3.3")

    // L'API Paper sert aussi aux tests (YamlConfiguration, Adventure) : pas de serveur requis.
    testImplementation("io.papermc.paper:paper-api:26.2.build.135-stable")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    // Paper 26.2 exige Java 25 : viser une version plus ancienne empêche Gradle de résoudre l'API.
    options.release.set(25)
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

// La version du plugin.yml est reprise du build : une seule source de vérité.
tasks.processResources {
    filteringCharset = "UTF-8"
    val v = project.version.toString()
    inputs.property("version", v)
    filesMatching("plugin.yml") { expand("version" to v) }
}

tasks.test { useJUnitPlatform() }

tasks.jar { archiveFileName.set("ItemCustomizer-${project.version}.jar") }
