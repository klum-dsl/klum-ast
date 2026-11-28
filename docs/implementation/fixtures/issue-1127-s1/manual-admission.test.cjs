/*
 * The MIT License (MIT)
 *
 * Copyright (c) 2015-2026 Stephan Pauxberger
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
'use strict';
// @Issue('1127'): real Git regression, not a CI selector or admission authority.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {execFileSync} = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

test('equal patches can produce unequal whole trees; event SHA is not checkout proof', t => {
  const directory = fs.mkdtempSync(path.join(os.tmpdir(), 's1-1127-'));
  t.after(() => fs.rmSync(directory, {recursive:true, force:true}));
  const git = (...args) => execFileSync('git', ['-C', directory, ...args], {encoding:'utf8'}).trim();
  const write = (name, content) => fs.writeFileSync(path.join(directory, name), content);
  const commit = message => { git('add', '.'); git('commit', '-qm', message); return git('rev-parse', 'HEAD'); };
  git('init', '-q', '--initial-branch=master');
  git('config', 'user.name', 'Fixture'); git('config', 'user.email', 'fixture@example.invalid');
  write('model', 'old\n'); write('context', 'original\n'); const base = commit('base');
  git('switch', '-qc', 'topic'); write('model', 'new\n'); const head = commit('topic');
  git('switch', '-q', 'master'); write('context', 'changed\n'); const liveBase = commit('neighbor');
  git('merge', '--no-ff', '-qm', 'integration', head); const checkout = git('rev-parse', 'HEAD');
  assert.equal(git('diff', '--binary', '--full-index', base, head), git('diff', '--binary', '--full-index', liveBase, checkout));
  assert.notEqual(git('rev-parse', `${head}^{tree}`), git('rev-parse', `${checkout}^{tree}`));
  assert.notEqual(head, checkout, 'stale event head cannot identify tested integration');
  const recomputedTree = git('merge-tree', '--write-tree', liveBase, head);
  assert.equal(git('rev-parse', `${checkout}^{tree}`), recomputedTree);
  const equalTreeCommit = git('commit-tree', recomputedTree, '-p', checkout, '-m', 'different identity');
  assert.notEqual(equalTreeCommit, checkout);
  assert.equal(git('rev-parse', `${equalTreeCommit}^{tree}`), recomputedTree);
  // Context-derived versions can differ even here; see the S1 runbook manual decision table.
});
