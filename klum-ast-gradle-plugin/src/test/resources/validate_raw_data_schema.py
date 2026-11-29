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
import importlib.metadata
import json
import sys
from decimal import Decimal
from pathlib import Path

from jsonschema import Draft202012Validator

assert importlib.metadata.version("jsonschema") == "4.23.0"
root = Path(sys.argv[1])
accepted = rejected = 0
for generation in (3, 4, 5):
    document = json.loads((root / f"raw-data-g{generation}.schema.json").read_text(), parse_float=Decimal)
    Draft202012Validator.check_schema(document)
    validator = Draft202012Validator(document)
    tree = {"literal.dotted.key": "8080", "false": False, "zero": 0,
            "huge": 123456789012345678901234567890, "exact": Decimal("1.234567890123456789E+200"),
            "rows": [{"$ref": "literal", "<<": [], "integers": [1, -2, 123456789012345678901234567890]}, None, {}, [], True]}
    for instance in ({"configuration": {}}, {"configuration": tree}, {"configuration": tree, "settings": tree}):
        assert validator.is_valid(instance), (generation, instance, list(validator.iter_errors(instance)))
        accepted += 1
    for instance in ({}, {"configuration": []}, {"configuration": "8080"}, {"configuration": None},
                     {"configuration": 0}, {"configuration": False}, {"configuration": {}, "settings": []},
                     {"configuration": {}, "unknown": {}}):
        assert not validator.is_valid(instance), (generation, instance)
        rejected += 1
    # The number branch also admits integers; the recursive union contains no member assertions/prose.
    value = document["$defs"]["klum::RawDataValue"]
    assert [branch["type"] for branch in value["anyOf"]] == ["object", "array", "string", "boolean", "number", "null"]
    assert "description" not in value and "minProperties" not in str(document)
print(f"RawData Draft 2020-12: 3 schemas; {accepted} accepted, {rejected} rejected")
