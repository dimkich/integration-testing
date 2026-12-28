# Reusable Iterator — `ResettableIterator`

[Russian version](../ru/ResettableIterator.md)

A Java `Iterator` is single-use: once fully traversed it is empty. The framework serialises objects several times
(assertion snapshots, diff, logging), and without protection the first pass would drain the iterator before the
application or the next assertion sees it. `ResettableIterator` solves this: traversal can restart as many times as
needed.

## Where it appears

* **Reading XML.** If a field has type `Iterator` (or `@JsonMapAsEntries` builds an iterator from entries), a
  `ResettableIterator` over a list is created instead of a plain iterator.
* **Writing XML.** Every `Iterator` uses a custom serializer that resets a `ResettableIterator` before and after
  writing, so the same object can be written several times.

## What it guarantees

* Traversal always starts from the first element: the serializer and the `@JsonMapAsEntries` entry converter call
  `reset()`, and `reset()` is available manually.
* A plain `Iterator` (for example, from application code) stays single-use — the mechanism only works for
  `ResettableIterator`.

## Example

```java
public class MyTestDto {
    private Iterator<String> data;
}
```

When the object is created from XML, the `data` field returns its elements from the beginning after any number of
serialisations.
