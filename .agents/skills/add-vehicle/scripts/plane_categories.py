"""Changes of the category files that the categories.py of the planes share."""
import json
import re
from pathlib import Path

CONFIG = Path("src/main/resources/config")


def natural(text):
    return [int(t) if t.isdigit() else t for t in re.split(r"(\d+)", text.lower())]


class Categories:
    """Changes single blocks of a category file and leaves every other line alone."""

    def __init__(self, name):
        self.path = CONFIG / f"{name}_categories.json"
        raw = self.path.read_bytes().decode("utf8")
        self.end = "\r\n" if "\r\n" in raw else "\n"
        self.text = raw.replace("\r\n", "\n")

    def span(self, name):
        start = self.text.find(f"\n    {json.dumps(name, ensure_ascii=False)}: {{\n")
        return None if start < 0 else (start + 1, self.text.index("\n    }", start) + 6)

    def block(self, name, data):
        body = json.dumps({name: data}, indent=4, ensure_ascii=False)
        return body[2:-2]

    def put(self, name, data, after=None):
        """Writes a category, a new one behind `after` or behind the last of its name's relatives that sorts before it."""
        at = self.span(name)
        if at:
            self.text = self.text[:at[0]] + self.block(name, data) + self.text[at[1]:]
            return
        end = self.span(after)[1]
        comma = self.text[end] == ","
        self.text = self.text[:end] + ",\n\n" + self.block(name, data) + ("," if comma else "") + self.text[end + comma:]

    def change(self, name, properties=None, items=()):
        at = self.span(name)
        data = json.loads("{" + self.text[at[0]:at[1]] + "}")[name]
        data["properties"].update(properties or {})
        data["items"] += [i for i in items if i not in data["items"]]
        self.put(name, data)

    def save(self):
        json.loads(self.text)
        self.path.write_bytes(self.text.replace("\n", self.end).encode("utf8"))


def rounds_of(belt):
    """The AddRound lines of a belt of definitions.py."""
    return [" ".join(f"{v:g}" if isinstance(v, (int, float)) else v.replace(" ", "_") for v in r if v != "") for r in belt[6]]
