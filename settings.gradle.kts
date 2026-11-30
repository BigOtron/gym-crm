rootProject.name = "gymcrm"

include("discovery-server", "trainer-workload")

// The Cucumber integration tests. The Docker images are built from the services' files only, without this
// folder, so their builds (and their dependency cache) don't depend on it.
if (file("integration-tests").isDirectory) {
    include("integration-tests")
}
