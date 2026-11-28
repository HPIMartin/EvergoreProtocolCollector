from release_step import NO_STEP

NO_DEVIATION = "Expected deviations: none, every difference between the two sides is a finding."
NOT_COMPARED = "The five run instants of the admin status are not compared: they differ by construction."


class Report:
    def __init__(self, findings, step=NO_STEP, expected=()):
        self.findings = findings
        self.step = step
        self.expected = expected

    @property
    def exit_code(self):
        return 1 if self.findings else 0

    def render(self):
        lines = [f"Findings ({len(self.findings)}):"]
        lines.extend(f"  - {finding}" for finding in self.findings or ["none"])
        lines.append(self._expected_additions() if self.step.additions else NO_DEVIATION)
        lines.append(NOT_COMPARED)
        lines.append("FAIL: the findings above need a decision" if self.findings else "PASS: no findings")
        return "\n".join(lines) + "\n"

    def _expected_additions(self):
        named = ", ".join(f"{addition.scope} field {addition.field}" for addition in self.expected) or "none"
        return (
            f"Expected additions of the step from {self.step.name}, each served by the candidate side only: {named}; "
            "every other difference between the two sides is a finding."
        )
