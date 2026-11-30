#
# The MIT License (MIT)
#
# Copyright (c) 2015-2026 Stephan Pauxberger
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
#

"""Issue #1132: independently validate the actual emitted RawData documents."""
import argparse
import importlib.metadata
import json
from decimal import Decimal
from pathlib import Path

from jsonschema import Draft202012Validator

assert importlib.metadata.version("jsonschema") == "4.23.0"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("directory", type=Path)
parser.add_argument("--require-packaged", action="store_true",
                    help="R3: require root and caller-pre-keyed body documents for Groovy 3, 4 and 5")
args = parser.parse_args()
root = args.directory
if args.require_packaged:
    missing = [root / f"raw-artifacts-{generation}" / name
               for generation in (3, 4, 5) for name in ("schema.json", "builder-body.schema.json")
               if not (root / f"raw-artifacts-{generation}" / name).is_file()]
    if missing:
        parser.error("R3 requires all six packaged schema documents; missing: " + ", ".join(map(str, missing)))
accepted = rejected = 0
schemas = 0
artifacts_present = args.require_packaged or any((root / f"raw-artifacts-{generation}").exists() for generation in (3, 4, 5))
for generation in (3, 4, 5):
    documents = [(root / f"raw-data-g{generation}.schema.json", {}, False)]
    artifacts = root / f"raw-artifacts-{generation}"
    if artifacts_present:
        documents.extend([(artifacts / "schema.json", {"service-id": "root"}, False),
                          (artifacts / "builder-body.schema.json", {}, True)])
    for path, key, body in documents:
        document = json.loads(path.read_text(), parse_float=Decimal)
        Draft202012Validator.check_schema(document)
        validator = Draft202012Validator(document)
        tree = {"literal.dotted.key": "8080", "false": False, "zero": 0,
                "huge": 123456789012345678901234567890, "exact": Decimal("1.234567890123456789E+200"),
                "rows": [{"$ref": "literal", "<<": [], "integers": [1, -2, 123456789012345678901234567890]}, None, {}, [], True]}
        accepted_payloads = [{"configuration": {}}, {"configuration": tree}, {"configuration": tree, "settings": tree}]
        if key or body:
            accepted_payloads[-1]["local-data"] = tree
        for payload in accepted_payloads:
            instance = dict(key, **payload)
            assert validator.is_valid(instance), (path, instance, list(validator.iter_errors(instance)))
            accepted += 1
        for payload in ({}, {"configuration": []}, {"configuration": "8080"}, {"configuration": None},
                        {"configuration": 0}, {"configuration": False}, {"configuration": {}, "settings": []},
                        {"configuration": {}, "unknown": {}}):
            instance = dict(key, **payload)
            assert not validator.is_valid(instance), (path, instance)
            rejected += 1
        if key:
            assert not validator.is_valid({"configuration": {}}), path
            rejected += 1
        if body:
            assert not validator.is_valid({"service-id": "forbidden", "configuration": {}}), path
            rejected += 1
        # The number branch admits integers; the shared union carries no member assertions/prose.
        value = document["$defs"]["klum::RawDataValue"]
        assert [branch["type"] for branch in value["anyOf"]] == ["object", "array", "string", "boolean", "number", "null"]
        assert "description" not in value and "minProperties" not in str(document)
        schemas += 1
print(f"RawData Draft 2020-12: {schemas} schemas; {accepted} accepted, {rejected} rejected")
