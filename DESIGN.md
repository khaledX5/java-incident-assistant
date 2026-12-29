# Design of the incident page

One page for the person on call, often at night and under pressure. It has one job: show what probably
went wrong, what to do first, and **why to believe it**.

## Direction: evidence map

What the team wrote is on the left, what follows from it is on the right, and a thread leads from every
passage to every claim that rests on it. The layout is the promise of the service: nothing is claimed
without a source. When there is no evidence there is no thread, only a gap with a dashed border.

Two other directions were drawn with the same incident and dropped:

- **Field manual**, a calm page with numbered notes in the margin. Good to read, but it looked like any
  documentation site and hid the sources in small numbers.
- **Control tower**, dark strips coloured by status, like flight strips. Best for watching many incidents,
  but the link between a claim and its source was only a label.

## Also check

A second document that also fits the alert stands below the claims, in the green of the team, and **no
thread leads to it**. That is the message: somebody wrote it, but nothing above rests on it. One sentence says the
same in words, because a missing line is easy to overlook.

## Changes that write the same section

When two changes write the same section and none is newer, a filled band above the map says so and names them. It is
the only filled warning on the page. It stands above the steps, because those may come from the change that is not
valid, and somebody under pressure reads the first step and starts.

## Missing runbooks

A second view for a second reader: not the person on call, but whoever has time to write a runbook. It lists the
alerts that nothing explains, the most repeated first. Every entry is the dashed gap of a refused incident, with
the number of refusals set large, because that number decides what to write first. It leads to the latest incident.

It is reached from a link below the incident and not from the strip, which belongs to the person on call.

## Tokens

They are defined once, at the top of [page.css](src/main/resources/static/page.css). Each colour is a pair
for light and dark, chosen by the system setting.

| Role | Light | Dark | Used for |
| --- | --- | --- | --- |
| ground | `#dedad3` | `#211b20` | the page and the open incident in the strip |
| strip | `#35202f` | `#120d11` | the incidents |
| claim | `#f8f7f4` | `#2f272d` | what the service says |
| source | `#c9d3c4` | `#34423a` | what the team wrote, nothing else |
| thread | `#9b4a5e` | `#c9788c` | the connection, the open incident, the focus ring |

- **Type:** Schibsted Grotesk, drawn for a news publisher, at 400 to 800. Code uses the monospace font of
  the system. The font is served from here (SIL Open Font License), so the page loads nothing from elsewhere.
- **Size:** the cause is set larger than the steps, because it is read first. Nothing is below 14 px.
- **Shape:** flat areas with square corners, no shadows. Depth would compete with the threads.

## Rules

- Green means "written by the team" and is never used for "good" or "solved".
- A status is always a word. The mark next to it is a small map: connected, not connected, still waiting.
- Text from alerts, runbooks and the model becomes text nodes, never markup.
- The page never moves away from the open incident by itself, not even when a newer one arrives.
- When the service stops answering, the page keeps what it has and says how old it is.

## Motion

The threads are drawn once, from the source to the claim, when an incident is opened. While the pointer is
on a box, everything that does not belong to it fades. Both are left out or instant with reduced motion.

## Narrow screens

Below 760 px there is no room for threads next to each other. Each claim then carries its sources right
below it, joined by a short piece of thread. Screen readers get this version at every width.

## No framework

The page is three files and has no build step. It shows two lists and one incident, and a framework would
bring a second toolchain into a Java project for that.

## Found while looking at it

- `hidden` has no effect on an `<svg>`: the symbols left an empty band above the strip. The tests had
  passed, so one of them now checks that the strip starts at the top.
- On a very wide screen the strip began far to the left of the text. Both now share one left edge.
- A command such as `-XX:NativeMemoryTracking=summary` broke after its first hyphen. Code now stays in one
  piece as long as it fits on a line.
