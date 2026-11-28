from collections import namedtuple

Addition = namedtuple("Addition", "scope field")
ReleaseStep = namedtuple("ReleaseStep", "name additions")

NO_STEP = ReleaseStep(name="", additions=())
RELEASE_STEP = ReleaseStep(
    name="0.4.0 to 0.5.0",
    additions=(
        Addition(scope="row", field="active"),
        Addition(scope="admin", field="collectionRunningSince"),
        Addition(scope="admin", field="nextCollectionFrom"),
    ),
)
