pluginManagement {
 repositories {
  val local = System.getenv("TRACTOR_LOCAL_MAVEN")
  if (local != null) {
   maven { url = uri("$local/google"); isAllowInsecureProtocol = true; content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
   maven { url = uri("$local/central"); isAllowInsecureProtocol = true }
   maven { url = uri("$local/plugins"); isAllowInsecureProtocol = true }
  } else { google(); mavenCentral(); gradlePluginPortal() }
 }
}
dependencyResolutionManagement {
 repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
 repositories {
  val local = System.getenv("TRACTOR_LOCAL_MAVEN")
  if(local != null) {
   maven { url = uri("$local/google"); isAllowInsecureProtocol = true; content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
   maven { url = uri("$local/central"); isAllowInsecureProtocol = true }
  } else { google(); mavenCentral() }
 }
}
rootProject.name = "Tractor Book"
include(":app")
