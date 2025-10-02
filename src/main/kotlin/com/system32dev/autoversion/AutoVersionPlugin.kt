package com.system32dev.autoversion

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.gradle.api.Plugin
import org.gradle.api.Project
import java.io.ByteArrayOutputStream
import java.io.File


@JsonIgnoreProperties(ignoreUnknown = true)
data class GitHubRelease(val tag_name: String)

open class AutoVersionExtension {
    var owner: String = "System32Dev"
    var repo: String = ""
}

class AutoVersionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val extension = project.extensions.create("autoversion", AutoVersionExtension::class.java)

        project.afterEvaluate {
            val owner = if (extension.owner.isEmpty()) project.rootDir.parentFile.name else extension.owner
            val repo = if (extension.repo.isEmpty()) project.rootProject.name else extension.repo

            val githubToken = System.getenv("GITHUB_TOKEN") ?: error("Missing GITHUB_TOKEN")

            val nextVersion = try {
                resolveVersion(project, githubToken, owner, repo)
            } catch (e: Exception) {
                e.printStackTrace()
                project.logger.warn("AutoVersionPlugin: Could not fetch latest version, defaulting to 1.0.0")
                "1.0.0"
            }

            project.version = nextVersion
            project.logger.lifecycle("AutoVersionPlugin: Set project version to $nextVersion")

            project.tasks.register("publish") {
                group = "SystemCore"
                description = "Sends the publish to server"
                dependsOn("shadowJar")

                doLast {
                    val jarFile: File = project.tasks.named("shadowJar").get().let { task ->
                        task.property("archiveFile").let { it as org.gradle.api.provider.Provider<*> }
                            .get() as org.gradle.api.file.RegularFile
                    }.asFile

                    val serverIP = System.getenv("SERVER_IP") ?: error("Missing SERVER_IP")

                    project.logger.lifecycle("📦 Publishing $jarFile to $owner/$repo:$nextVersion ...")

                    project.exec {
                        commandLine(
                            "curl",
                            "-X", "POST",
                            "-F", "file=@${jarFile.absolutePath}",
                            "-F", "org=$owner",
                            "-F", "projectName=$repo",
                            "-F", "version=$nextVersion",
                            "-F", "githubToken=$githubToken",
                            serverIP
                        )
                    }
                }
            }
        }
    }

    private fun resolveVersion(project: Project, githubToken: String, owner: String, repoName: String): String {
        val buildDir = project.layout.buildDirectory.get().asFile
        val createdFlag = File(buildDir, "repo_created.flag")

        if (!createdFlag.exists()) {
            val checkRepo = ByteArrayOutputStream()
            project.exec {
                commandLine(
                    "curl", "-s", "-o", "/dev/null", "-w", "%{http_code}",
                    "-H", "Authorization: token $githubToken",
                    "https://api.github.com/repos/$owner/$repoName"
                )
                standardOutput = checkRepo
                isIgnoreExitValue = true
            }
            val code = checkRepo.toString().trim()
            if (code == "404") {
                project.logger.lifecycle("📦 Creating repository $owner/$repoName ...")

                val jsonFile = File(buildDir, "repo.json")
                jsonFile.writeText("""{"name":"$repoName","private":true}""")
                val githubApiUrl = if (owner == "system32developer") {
                    "https://api.github.com/user/repos"
                } else {
                    "https://api.github.com/orgs/$owner/repos"
                }

                project.exec {
                    commandLine(
                        "curl",
                        "-X", "POST",
                        "-H", "Authorization: Bearer $githubToken",
                        "-H", "Accept: application/vnd.github+json",
                        "-H", "Content-Type: application/json",
                        "--data", "@${jsonFile.absolutePath}",
                        githubApiUrl
                    )
                    standardOutput = ByteArrayOutputStream()
                    errorOutput = ByteArrayOutputStream()
                    isIgnoreExitValue = true
                }

                if (!File(project.rootDir, ".git").exists()) {
                    project.exec { commandLine("git", "init") }
                }
                project.exec {
                    commandLine("git", "remote", "add", "origin", "https://github.com/$owner/$repoName.git")
                }

                createdFlag.writeText("done")
            } else {
                project.logger.lifecycle("✅ Repository $owner/$repoName already exists.")
                createdFlag.writeText("done")
            }
        }

        val output = ByteArrayOutputStream()
        project.exec {
            commandLine(
                "curl", "-s",
                "-H", "Authorization: token $githubToken",
                "https://api.github.com/repos/$owner/$repoName/releases/latest"
            )
            standardOutput = output
            isIgnoreExitValue = true
        }

        val json = output.toString().trim()
        val tagRegex = """"tag_name"\s*:\s*"([^"]+)"""".toRegex()
        val tag = tagRegex.find(json)?.groupValues?.get(1)

        return tag?.let { incrementVersion(it.removePrefix("v")) } ?: "1.0.0"
    }

    private fun incrementVersion(version: String): String {
        val parts = version.split(".").map { it.toIntOrNull() ?: 0 }.toMutableList()
        while (parts.size < 3) parts.add(0)

        if (parts[2] >= 9) {
            parts[1] += 1
            parts[2] = 0
        } else {
            parts[2] += 1
        }
        return "${parts[0]}.${parts[1]}.${parts[2]}"
    }
}
