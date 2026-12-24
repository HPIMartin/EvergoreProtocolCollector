from collections import namedtuple

Addition = namedtuple("Addition", "scope field")
ReleaseStep = namedtuple("ReleaseStep", "name additions")

NO_STEP = ReleaseStep(name="", additions=())
RELEASE_STEP = ReleaseStep(name="0.5.1 to 0.6.0", additions=())
