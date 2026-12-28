package com.networknt.codegen;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.codegen.rest.OpenApiLightGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeneratedBuildTest {
    @Test
    void multiModuleDependenciesUseDistinctCoordinatesAndManagedVersions(@TempDir Path output) throws Exception {
        var builder = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder();
        var xpath = XPathFactory.newInstance().newXPath();
        for (String group : List.of("com.networknt", "org.example")) {
            ObjectNode config = (ObjectNode) Generator.jsonMapper.readTree(getClass().getResourceAsStream("/configKafka.json"));
            config.put("groupId", group);
            config.put("multipleModule", true);
            config.put("buildMaven", true);
            Path dir = output.resolve(group);
            new OpenApiLightGenerator().generate(dir.toString(),
                    Generator.yamlMapper.readTree(getClass().getResourceAsStream("/openapi.yaml")), config);

            var parent = builder.parse(dir.resolve("pom.xml").toFile());
            assertEquals("25", xpath.evaluate("/project/properties/java.version", parent));
            assertTrue(Files.readString(dir.resolve("docker/Dockerfile")).contains("azul/zulu-openjdk-alpine:25"));
            assertTrue(Files.readString(dir.resolve("docker/Dockerfile-Slim")).contains("amazoncorretto:25"));
            String managed = "/project/dependencyManagement/dependencies/dependency";
            assertEquals("0", xpath.evaluate("count(" + managed + "[not(version)])", parent));
            assertEquals("import", xpath.evaluate(managed + "[artifactId='jackson-bom']/scope", parent));
            String prefix = group.equals("com.networknt") ? config.get("artifactId").textValue() + "-" : "";
            for (String module : List.of("server", "service", "client")) {
                var child = builder.parse(dir.resolve(module + "/pom.xml").toFile());
                assertEquals(prefix + module, xpath.evaluate("/project/artifactId", child));
                assertEquals("${project.version}", xpath.evaluate(managed + "[artifactId='" + prefix + module
                        + "' and groupId='" + group + "']/version", parent));
            }
            var server = builder.parse(dir.resolve("server/pom.xml").toFile());
            String deps = "/project/dependencies/dependency";
            assertEquals("${version.light-4j}", xpath.evaluate(deps + "[artifactId='cache-explorer']/version", server));
            assertEquals(group, xpath.evaluate(deps + "[artifactId='" + prefix + "service']/groupId", server));
            assertEquals("server", xpath.evaluate("/project/build/finalName", server));
        }
    }

    @Test
    void nativeLambdaUsesTheSameFrameworkVersionAsLambda() throws Exception {
        var config = Generator.jsonMapper.readTree(getClass().getResourceAsStream("/configlambdamaven.json"));
        String lambda = templates.lambda.pom.template(config, "example").render().toString();
        String nativeLambda = templates.lambdanative.pom.template(config, "example").render().toString();
        var xpath = XPathFactory.newInstance().newXPath();
        var builder = DocumentBuilderFactory.newDefaultInstance().newDocumentBuilder();
        String version = "/project/properties/version.light-4j";
        String expected = xpath.evaluate(version, builder.parse(new InputSource(new StringReader(lambda))));
        assertEquals(expected, xpath.evaluate(version, builder.parse(new InputSource(new StringReader(nativeLambda)))));
        Properties gradle = new Properties();
        gradle.load(new StringReader(templates.lambdanative.gradleProperties.template().render().toString()));
        assertEquals(expected, gradle.getProperty("light4jVersion"));
    }
}
