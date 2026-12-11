from collections import namedtuple

Addition = namedtuple("Addition", "scope field")
ReleaseStep = namedtuple("ReleaseStep", "name additions")

NO_STEP = ReleaseStep(name="", additions=())
RELEASE_STEP = ReleaseStep(
    name="0.5.0 to 0.5.1",
    additions=(Addition(scope="admin", field="lastStockReadingFailure"),),
)
