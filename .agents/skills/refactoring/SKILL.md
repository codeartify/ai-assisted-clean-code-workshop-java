---
name: refactoring
description: Use when asked to refactor, clean up or improve the design of existing code, to run the refactoring loop (safety net, Composed Method, move methods, hidden concepts) until a full pass changes nothing and the exit criteria hold.
---

# Refactoring

Improve the design of existing code without changing its behaviour, in passes, until nothing is left to improve. The
rules are in `.github/instructions/software-design.instructions.md` (rule IDs M1–T10), with a full Avoid/Prefer example
for each rule in `references/examples.md`; read the examples before the first pass. This skill is the order in which
to apply them and the point at which you are done. Where rules pull in different directions, the *Rule order* section
of the instructions decides (move before naming). Do not stop after one pass: a pass that changed something is
followed by another.

## Exercise boundaries

When `.recording/TASK.md` exists, its task scope and preserved behavior take priority over a general refactoring rule. Otherwise, use the user's requested scope, applicable `AGENTS.md`, and the existing public contract. Preserve I/O ordering, lookup fallbacks, transaction behavior and observable failures. When narrowing a read would skip existing I/O/failures, retain it and record an explicit M7 exception. Search outside the touched methods to discover existing concepts, but do not edit unrelated endpoints or consolidate their conversions.

## Before the first pass

1. **Scope.** List the public methods in scope (the ones named by the user, plus the private methods they call).
   Write them as a checklist into `docs/playbooks/plans/YYYY-MM-DD-refactoring-<class>.md`, one line per method with
   the columns *composed*, *moved*, *concepts*, *tests*. This file is how a later run continues after a stop. Skip the
   file when the scope is three methods or fewer; track them in the session instead.
2. **Safety net.** Invoke the **non-brittle-tests** skill before writing or changing any test, including extending
   existing ones. For every method in scope, check that tests cover its branches. If not, write characterization
   tests first (testing guide › Characterization tests).
   Keep added characterization tests separate from the production refactoring in the diff.
3. **Fast test loop.** Use the focused and full test commands from `.recording/TASK.md` when present, otherwise from `AGENTS.md`; run tests once per pass,
   not per edit.

## One pass

Work through the checklist in this order; one rule at a time, smallest step first.

1. **Compose (M1, M2).** Each public method reads like a news article: a few named steps, each a domain concept that
   returns at most one result for the next step. Group lines that belong together into a private method named after
   that concept. Use the existing English business vocabulary for new names; preserve the HTTP contract.
2. **Clean the steps (M3–M8, C1–C6, S1–S8).** Apply the method-level rules inside every extracted method. Move every
   declaration next to its first use, into the branch that needs it (M7). Diff the branches of every `if`/`else` and
   early `return`: what they share (same constructor, factory, gateway call, return) moves out, and the condition
   only decides the value that differs, extracted into a query named after it (C6). Inline every method that only forwards to
   one call, including wrappers that existed before and those that became pass-throughs after an extraction (M8).
   Naming creates new low-level lines: check the result against step 1 again before moving on. Variables that only
   build one value below the level of the rest are a hidden step (M3).
3. **Move (T2, T8, T9, T10, Emerging Design).** Check every touched line, not only private methods — public and static methods,
   creation methods, lambdas and explaining variables included, also code you just wrote in this pass:
   - For every private method: which state does it really use? If that is mainly one parameter's type, move it there
      as public; if no type holds that state yet, wrap it (T1) and move the method in.
   - For every collection that is queried (`stream()` with `filter`/`find`/`anyMatch`, `size()`, `isEmpty()`, first
      element), as parameter, local variable or field: wrap it in a first-class collection named after the type it
      wraps, or reuse the existing one, and move the query in as a method named after its intention (T9). The same
      holds for a collection that crosses a port or public method as a domain concept, even if nobody queries it.
   - **Search before you write a stream or a conversion (mandatory).** For every collection element type you touch,
      search the module for an existing first-class collection of that type (a class whose only field is a `List`/`Set`
      of it) and add the method there instead of in the caller. For every conversion you write or move, search the
      module, not only the scope, for other copies of it and replace them with one creation method (T3). Record both
      searches and their findings in the checklist.
   - For every method that builds another first-class collection from its own elements (filter or map, then the
      target's factory): move the derivation into the target as `Target.from(sourceElements)` and make the plain
      factory non-public (`MutierbareAngebote.from(angebote)`). If the target's module cannot see the source type
      (a shared-kernel type such as `AngebotNummern`), the source collection keeps the conversion (T3).
   - For every call on the result of another call (`a.getB().doC()`, outside stream/Optional/builder pipelines): if you
      own the type, add a query or command on the nearest object named after the concept (`a.doC()`), delegating one
      level per type, and call that instead. If you cannot change the type, assign the reached value to an explaining
      variable named after the concept (T8).

   Factories create, domain objects decide, services orchestrate I/O. Never cross a layer boundary. When a move would
   need a gateway, repository or service inside a domain object, keep the read in the service and pass the data in
   instead, as a domain value if it is needed per element (T10). Before adding a
   getter-style query to a type mapped by MapStruct, check that no mapping target has a property of that name.
4. **Find hidden concepts (T1, T3).** Methods sharing the same parameters → a private record named after the concept,
   with the behaviour that uses those values. Callers assembling the same factory arguments → one creation method per
   purpose. Before creating a creation method, search the module for copies of the same conversion, also outside the
   scope, and replace them.
5. **Verify and record.** Run the tests and the review checklist (`references/review-checklist.md`). Tick the checklist, record the pass and its checks in the session. Commit only when requested by the recording workflow.

Then start the next pass. Internal Java signatures within this feature may change with callers updated. Preserve REST and cross-feature contracts; report any required behavior change separately.

## Done when

A full pass changes nothing, and all of these hold for every method in scope:

- [ ] Every public method is a short sequence of named steps on one level of abstraction.
- [ ] No private method works mainly on another type's data (it would have moved in step 3).
- [ ] No touched domain object (aggregate, entity, value object, tiny type, first-class collection) takes, stores or
   calls a gateway, repository, service, validator or clock; services read and pass data in (T10).
- [ ] No method only forwards to one other call (M8).
- [ ] No `if`/`else` repeats the same calls in its branches; each condition decides only what differs (C6).
- [ ] No touched line calls a method on the result of another call (`a.getB().doC()`) outside fluent pipelines; owned
   types answer themselves, foreign DTOs go through a named variable (T8).
- [ ] No parameter set or argument assembly repeats across methods.
- [ ] No touched method queries a raw collection; queried collections and collections that cross a port as a concept
   are first-class collections (T9).
- [ ] No touched method takes, stores or returns a `Stream` or a generic `java.util.function` type (`Consumer`,
   `Function`, `Supplier`, `Predicate`, …); passed behaviour has a domain type of its own (e.g. a port), and no
   first-class collection delegates generically to its values (S7, S8).
- [ ] The searches for existing collection wrappers and for copies of each conversion are recorded in the checklist,
   and every hit was used or replaced.
- [ ] The local review checklist is satisfied; report justified exceptions.
- [ ] The final review covers M/C/S/T rules in the touched methods; no unavailable reviewer agent is assumed.
- [ ] The tests are green, and every behaviour that had a test before still has one.
- [ ] All new or changed tests follow **non-brittle-tests** (observable results, no stubbed logic under test).

Only then report the refactoring as complete, including commands and results. If you must stop earlier (budget, timeout,
user), leave the checklist file and the last commit consistent and say which pass and method is next.

## Red flags — keep going

| Thought | Reality |
|---|---|
| "The method is shorter now, good enough." | Shorter isn't composed. Run steps 3 and 4. |
| "These private methods are fine in the service." | Check each: which data does it use? |
| "The wrapper has a nice name / an annotation." | A forward is not a concept; private interceptors don't run (M8). |
| "It's a public creation method, step 3 doesn't apply." | Step 3 covers every touched line, also code written this pass. |
| "I'll name the chain with an explaining variable." | Only for types you can't change. If you own it, let the nearest object answer (T8). |
| "The move made this variable unnecessary." | Moves don't remove names M3 still needs; check the argument list again. |
| "Every value has its own variable now." | Variables that only build one value below the level of the rest are a hidden step: a query named after the value (M1) or a creation method on its type (T3); the receiver keeps its domain-type parameter. |
| "Each branch is a clear, complete case." | If both branches call the same constructor or factory and differ in one value, the `if` belongs to that value only (C6). |
| "This private method is already a step." | If several of its lines only build one value for the rest, that is a step inside the step (M3). A single read-and-convert pair may stay. |
| "The domain already uses German verbs, I'll match them." | New names use the existing English business vocabulary. |
| "`getValue()` is just unwrapping." | Only in adapters and mappers; elsewhere overload the callee for the tiny type (T8). |
| "The gate violation was there before." | A touched method must pass the gates, its signature included. |
| "Same three parameters again, but it works." | That is a missing concept (T1). |
| "It's just a `List`, there is no type to move the query to." | A queried collection is a missing type: wrap it and move the query in (T9). |
| "Returning the stream saves a `toList()`." | A `Stream` is no type to pass around; return a collection or move the queries into a first-class collection (S7). |
| "The list is only passed on to the gateway." | If it crosses a port as a domain concept, it is a first-class collection too (T9). |
| "The decision belongs to the entity, so I'll pass it the gateway." | Domain objects stay plain Java objects. The service reads through the port and passes the data in (T10). |
| "A `forEach(Consumer)` on the collection removes the `getValues()` chain." | That passes generic behaviour instead of data. Give the collection an intention-named method, or let the caller iterate the values (S8). |
| "A `Supplier`/`Function` parameter keeps this flexible." | Generic `java.util.function` types hide what is passed. Pass the data, or give the behaviour a domain type such as a port (S8). |
| "The source collection filters, the target just wraps the result." | The target decides which elements it holds: `Target.from(sourceElements)`, plain factory non-public (T3). |
| "The conversion only appears in my class." | Search the module first; copies outside the scope are the usual case (T3). |
| "Tests are slow, I'll run them at the end." | Once per pass, with the fast loop. |
 
## Recording example

Read `references/fitness-examples.md` alongside the general Prefer/Avoid examples. Treat its proposed types as design options and preserve the behavioral contract in `.recording/TASK.md` when present, otherwise the current task and repository requirements.
