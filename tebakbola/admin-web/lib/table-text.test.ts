import assert from "node:assert/strict";
import { test } from "node:test";
import { parseTable, toText } from "./table-text.ts";

test("bolak-balik dan tempelan dari Excel", () => {
  const text = "Persib; 5; 1; 0; 9; 2; -3\nPersija; 0; 1; 5; 2; 9";
  const { rows, errors, warnings } = parseTable(text);
  assert.deepEqual([errors, warnings], [[], []]);
  assert.equal(rows[0]!.adjustment, -3);
  assert.equal(toText(rows), text);
  assert.deepEqual(parseTable(text.replaceAll("; ", "\t")).rows, rows);
});
test("menunjuk baris yang salah", () => {
  assert.match(parseTable("A; 1; 0; 0; 1; 0\nB; 1; x; 0; 1; 0").errors[0]!, /Baris 2/);
  assert.match(parseTable("A; 1; 0; 0; 1; 0\na; 0; 0; 1; 0; 1").errors[0]!, /dua kali/);
  assert.equal(parseTable("A; -1; 0; 0; 1; 0").errors.length, 1);
  assert.equal(parseTable("").errors.length, 1);
});
test("memperingatkan bila jumlahnya janggal", () => {
  assert.equal(parseTable("A; 2; 1; 0; 5; 0\nB; 0; 0; 1; 0; 1").warnings.length, 3);
});
