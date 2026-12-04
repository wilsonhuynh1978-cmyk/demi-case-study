# Demi: a home-built assistant, and why most people should try a ready-made one first

This is a written case study with a small claim checker. I built an AI assistant for my family and called her Demi. When I started, nothing like her could be bought. Now ready-made assistants exist. So this repo tells the story, sets out facts about four ready-made assistants (each fact with its source page and the date I checked), shares the rules I settled on for how an assistant should speak, and says what I would do now.

Author: Wilson Huynh.

## What it solves

People ask whether they should build their own AI assistant. This is one honest attempt, with what it cost and what failed, and a table of facts you can check yourself.

It also solves a smaller problem. A table of facts about products goes out of date fast. The claim checker in this repo fails when a fact has no source, no date, a source that is not the maker's own site, or a date older than 60 days. It also fails when the table in this README no longer matches the data file.

## Who it's for

Anyone thinking about an AI assistant for themselves or their family, and anyone who has to explain the difference between a chatbot and an agent to someone else. You do not need to be technical to read the story. You need Node 22.18 or later only if you want to run the checks and the code.

## A chatbot answers

A Chatbot is an AI you ask and it answers. It does nothing until you speak. You type a question, it gives an answer, and that is the end of it. Most people have used one. It cannot read your mail, it cannot see your calendar and it cannot add a reminder. If it gets something wrong, the worst case is a wrong answer.

## An agent acts

An Agent is an AI that can also do things for you, such as read mail or add a reminder. That is a big step. It no longer waits for a question. It can notice that your calendar has a clash and tell you, or draft a reply to a message. If it gets something wrong, the worst case is a wrong action, and sometimes you are not watching when it happens.

## The harness and the controls around it

The Harness is everything built around the AI that decides what it may see and do. Think of the AI as a very capable new employee. The harness is the door pass that says which rooms they can enter, the sign-off sheet that says which jobs need a manager's yes, and the rule about when they may speak up. The AI alone is the employee. The harness is what makes it safe to hire them.

```mermaid
flowchart LR
    A[Chatbot: you ask, it answers] --> B[Agent: it can also do things]
    B --> C[Harness: what it may see and do]
    C --> D[An assistant you can trust with real jobs]
```

## What can go wrong

An agent can misread a message and act on the wrong thing. It can act on a fact that has changed since it last looked. It can do too much, or say too much, or say it too often. It can be fooled by text it reads, because an email or a web page can contain words that look like orders. It can see something private that it did not need to see.

I do not describe how my own controls work. A description of how a safety control works is also a map for someone who wants to get round it. What I can tell you is that every control I built exists because I could see one of these risks.

## Why I built my own

When I started, nothing like it could be bought. I wanted a helper that lived where my family already talks, watched the calendar and the mail, and told me about the things that mattered. So I built one. Demi is the name I gave my family's assistant.

Demi lives in a messaging app my family already uses. Her jobs are a morning brief, watching the calendar and mail, reminders, and asking before she acts. That is all I say about her jobs here, on purpose.

This kind of Home-built assistant is an agent you assemble and run yourself. That is very different from a Ready-made assistant, which is an agent you sign up for, built and run by a company.

## What it cost me

Building her took months of evenings and weekends. She needs upkeep every week. I give no money figures because the real cost was my time, and because I never added it up in dollars.

Most of the work was not the AI. It was the harness around the AI: what she may see, when she may speak, what she must ask first. That part is slow, and it never quite ends.

## What is ready-made today

The table below says only what each maker's own page says, with the page and the date I checked. It is not a review, a test or a ranking, and it will go out of date.

<!-- claims:start -->
| | Muse (Meta) | dots (OpenAI) | Grok Bot (SpaceXSI) | Duet (Anthropic) | Demi (home-built) |
|---|---|---|---|---|---|
| What it is and where you talk to it | Meta says "Muse is a personal AI agent" and that talking to it "works just like messaging another person", in the Muse app or directly in WhatsApp. ([source](https://about.fb.com/news/2026/09/introducing-muse-personal-ai-agent/), checked 2026-12-04) | OpenAI says "Dots are remarkably capable, always-on agents built to handle everything" and "Your dot is always within reach, whether it is through ChatGPT, Slack, or Teams." ([source](https://openai.com/index/introducing-dots/), checked 2026-12-04) | The maker's page says "Grok Bot is your team of always-on agents" and "Grok Bot is in beta", and that you can message a Bot from your phone or desktop. ([source](https://grok.com/news/introducing-grok-bot), checked 2026-12-04) | Anthropic says "Claude Duet is a proactive agent that understands what needs your attention" and "Message Claude Duet in the app like a teammate you trust, through text or voice with no prompts or setup." ([source](https://claude.com/product/claude-duet), checked 2026-12-04) | A home-built assistant that lives in a messaging app my family already uses. |
| What it can do for you | Meta says "It can handle tasks, like sending an email or booking travel, and it can take on big audacious goals." ([source](https://about.fb.com/news/2026/09/introducing-muse-personal-ai-agent/), checked 2026-12-04) | OpenAI says "Dots can do nearly anything using their own cloud computer, their own browser, and the apps you've connected." ([source](https://openai.com/index/introducing-dots/), checked 2026-12-04) | The maker's page says "They have their own computer, work inside tools and apps like you do, and keep working 24/7." ([source](https://grok.com/news/introducing-grok-bot), checked 2026-12-04) | Anthropic says "It takes on tasks of all sizes, keeps working while you're away, and waits for your ok when it matters." ([source](https://claude.com/product/claude-duet), checked 2026-12-04) | A morning brief, watching the calendar and mail, and reminders. |
| Acts alone or asks first, in the maker's words | Meta says "Muse checks with the person before sensitive actions like sending an email or making a purchase." ([source](https://about.fb.com/news/2026/09/introducing-muse-personal-ai-agent/), checked 2026-12-04) | OpenAI says "Dots start with built-in rules for when to act independently and when to ask for approval." ([source](https://openai.com/index/introducing-dots/), checked 2026-12-04) | The maker's page says "They finish jobs end to end, and only come back when something needs your approval." ([source](https://grok.com/news/introducing-grok-bot), checked 2026-12-04) | Anthropic says "Claude Duet asks you before sensitive operations like sending messages or paying." ([source](https://claude.com/product/claude-duet), checked 2026-12-04) | She asks before she acts. |
| Price and free tier | Meta says "It's free for most of what people need, with subscription plans for people who want to do more." No prices are given on that page. Check the maker's page for today's price. ([source](https://about.fb.com/news/2026/09/introducing-muse-personal-ai-agent/), checked 2026-12-04) | OpenAI says "Your first dot is included in your Pro or Business Premium plan at no extra cost." Check the maker's page for today's price. ([source](https://openai.com/index/introducing-dots/), checked 2026-12-04) | The maker's pricing page lists Grok Bot in its Premium plan at "$30/month" and includes it in the higher plans above it, and says "Prices subject to change." That page does not list Grok Bot on its Free plan, shown at "$0/month". Check the maker's page for today's price. ([source](https://grok.com/pricing), checked 2026-12-04) | Anthropic says "During the research preview, Claude Duet is included with Pro, Max, and Ultra plans at no extra cost." Check the maker's page for today's price. ([source](https://support.claude.com/en/articles/17631495-get-started-with-claude-duet), checked 2026-12-04) | The cost is my time: months of evenings and weekends to build, and upkeep every week. |
| Where it is available | Meta says "Muse is rolling out in the US on iOS, Android, and muse.ai, and coming soon to AI glasses." The related-news box on that same page lists a later article, "Muse Is Now Available in Singapore". ([source](https://about.fb.com/news/2026/09/introducing-muse-personal-ai-agent/), checked 2026-12-04) | OpenAI says "Dots are rolling out today in ChatGPT to Pro and Business Premium users in eligible markets" and "Enterprise users (including Edu and Healthcare) can try the beta when their workspace admin enables it." ([source](https://openai.com/index/introducing-dots/), checked 2026-12-04) | The maker's help page says "Use the Grok Bot desktop app on macOS, Windows, or Linux, or the companion app on iOS or Android." It does not state which countries. ([source](https://docs.grok.com/grok-bot/faq), checked 2026-12-04) | Anthropic says "Available in Pro, Max, and Ultra plans in the US, India, Indonesia, Brazil & Japan", "Claude Duet is a research preview on a waitlist for Claude Pro, Max, and Ultra subscribers in the US, India, Indonesia, Brazil & Japan" and "Claude Duet is a standalone app for iOS and Android." The page adds "On a computer, you can open it on the web at claude.ai." ([source](https://claude.com/product/claude-duet), checked 2026-12-04) | One family only. |
<!-- claims:end -->

After about two weeks of using one of them, here is my own view. It is my opinion, not a test: "I'm trying Muse right now and it is so good."

I'm a paying customer of some of these and have no other tie to any of them.

Here is where they are ahead of mine, plainly. They are built by teams and run by companies, so I do not have to build or maintain anything. They are meant for many people, and mine is for one family. Most people should try one of these first.

## How an assistant should speak

I used Muse for about two weeks and noticed what it does and does not say. The rules below came from that. Before I wrote them, my own assistant sometimes told me about things that did not matter, and some of her warnings were false alarms. These rules fixed that.

In these rules "he" and "his" mean me, the owner.

- A loose end is something with a deadline or a choice only the owner can make.
- Each one gets three touches at most: notice, reminder, last call; then silence, and one line in the next morning brief.
- Before every touch she checks the source again and stays quiet if it no longer holds.
- If it goes away she says so in one line.
- If she was wrong she corrects it in one message.
- His answer closes it.
- Five unprompted messages a day at most, everything counted; urgent alerts and reminders he set himself are outside the count.
- A last call for something due today may go over the five.
- Ideas with no deadline never become a message: three idea cards at most wait in the app.
- Routine events get no nudge unless something clashes.
- Nothing about the system itself reaches the chat unless he must act.
- Email: she drafts, he sends.

On 4 December 2026, all of them are live except two that are still being rolled in: the email rule in this exact form, and touches that start from mail. Already true today: no email to another person goes out without my say-so.

```mermaid
flowchart TD
    A[Loose end found] --> G{Check the source again}
    G -->|It no longer holds| H[Stay quiet, say so in one line if it was raised]
    G -->|Still true| I[Send the next touch: notice, reminder or last call]
    I --> J{Did he answer?}
    J -->|Yes| K[Closed]
    J -->|No| L{Three touches sent?}
    L -->|No| G
    L -->|Yes| E[Silence]
    E --> F[One line in the next morning brief]
```

## Talking to her, and showing her things

I wanted to talk to her, not type at her. So there is a phone app and a page. The phone app is where the voice lives.

On a call the app shows live captions. A "Look" button shares the camera, and so does asking her out loud to look, so she answers from what is in view. I can tap a thing on screen to ask about it. Only "stop" and a few short spoken commands interrupt her. Faces are blurred at home before a picture reaches a cloud model, except one travel feature where I chose speed.

The Demi page is the other half. It has a chat thread, cards for what she is chasing, approve buttons and tap replies.

What made it feel like a conversation, and what failed first:

- She keeps listening after a question, so I can answer without tapping.
- The first version lowered her volume at any noise in the room. That was wrong. Now only "stop" and a few short spoken commands interrupt her, and other noise and other talk are ignored.
- A small delay before each reply is noticeable on a call. Any step that adds delay has to earn its place.
- On the first call of the day she starts with what matters today and asks if I want more.
- Camera sharing needs a clear sign that it is on. Mine is a red frame, so I always know.
- On the page, tap replies and approve buttons beat typing. A decision should take one tap.
- Each loose end she is chasing has a card on the page with a "Drop it" button. A visible list means I never have to ask what she is chasing.

```mermaid
flowchart LR
    A[My voice] --> B[The model]
    B --> C[Her voice]
    D[Camera, only if I tap Look or ask her to look] -.-> B
```

## The app's code

This repo now holds real code from the phone app, the home-computer relay and the page, so you can read how the conversation and the camera sharing work. It is a part of the code, not all of it. Every file under `app/` is one of three things:

- **real**: copied from my system and cleaned. Names, addresses and settings that belong to my family were taken out. Parts were also cut out, and a few lines were changed so the rest can run here.
- **stand-in**: written for this repo, so that the real parts can run on made-up data.
- **read-along**: real code published to be read, with the result of a private test run stated. This repo does not promise it builds on your machine. All the Kotlin is read-along, and there is no build file for it.

The map of `app/`:

- `app/phone/call/` and `app/phone/see/`: the phone app's call and camera code (Kotlin, read-along).
- `app/relay/core/`: the relay's turn-taking pieces (Python, real). A turn is one person's go at speaking.
- `app/relay/stub/` and `app/relay/talk.py`, `app/relay/call_demo.py`: a stub relay and two small programs that run it (Python, stand-in, plus the real pretend phone). The stub model is `SlowMockBrain` in `app/relay/core/brain.py`, which is real code.
- `app/page/ui/`: the chat column of the Demi page (TypeScript, real).
- `app/page/fake/` and `app/page/site/`: a fake gateway and the small site that serves the page on made-up data (TypeScript, stand-in).

Every file, with its label:

| Files | Label |
|---|---|
| `app/phone/call/`: `CallProto.kt`, `CallModel.kt`, `CallAnim.kt`, `Relisten.kt`, `DemiState.kt`, `Wav.kt`, `Outbox.kt`, `CallLayout.kt`, `MicLevel.kt`, `CallCounters.kt` | real, read-along |
| `app/phone/call/test/`: `CallProtoTest.kt`, `CallAudio2132Test.kt`, `CallModelTest.kt`, `CallAnimTest.kt`, `DemiStateBeatsTest.kt`, `CallLayoutTest.kt`, `RelistenTest.kt`, `WavOutboxTest.kt` | real, read-along |
| `app/phone/see/`: `FramePick.kt`, `ShareFlow.kt`, `CamProto.kt`, `CamBus.kt`, `MidTurn.kt`, `TapMath.kt`, `HudCore.kt`, `RelayAuthException.kt` | real, read-along |
| `app/phone/see/test/`: `FramePickTest.kt`, `ShareFlowTest.kt`, `CamProtoTest.kt`, `MidTurnLookTest.kt`, `TapMathTest.kt` | real, read-along |
| `app/relay/core/`: `brain.py`, `stopword.py`, `turns.py`, `vad.py`, `coord_scrub.py`, `callcfg.py` | real |
| `app/relay/core/__init__.py`, `app/relay/stub/__init__.py` | stand-in |
| `app/relay/stub/call_client.py` (the pretend phone) | real |
| `app/relay/stub/relay.py` (the stub relay) | stand-in |
| `app/relay/talk.py`, `app/relay/call_demo.py` | stand-in |
| `app/relay/test/`: `python.mjs`, `talk.test.mjs`, `call_demo.test.mjs` | stand-in |
| `app/page/ui/`: `DemiApp.tsx`, `RichText.tsx`, `demi-chips.ts`, `demi-chips.test.mjs`, `demi-types.ts`, `DemiFace.tsx`, `demi.module.css`, `format.ts`, `useKeyboardViewport.ts` | real |
| `app/page/ui/`: `useNow.ts`, `words.ts`, `stand-in.css` | stand-in |
| `app/page/fake/`: `fakeGateway.ts`, `fakeData.ts`, `fakeGateway.test.ts` | stand-in |
| `app/page/site/`: `next.config.ts`, `tsconfig.json`, `start.mjs`, `start.test.mjs`, `app/layout.tsx`, `app/page.tsx`, `app/api/fake-demi/route.ts` | stand-in |

The front doors, where tests and readers should start:

- `app/relay/talk.py`: text in, a stub model answers, sentences come out, and the word "stop" cuts her off. Its last line is `TALK: OK` or `TALK: FAIL (<why>)`.
- `app/relay/call_demo.py`: starts the stub relay on this computer, a pretend phone calls it, says a made-up line, hears sentences come back and says "stop". Its last line is `CALL: OK` or `CALL: FAIL (<why>)`.
- `app/page/ui/DemiApp.tsx` is the page's entry. Its tested doors are `app/page/ui/demi-chips.ts` (tap replies) and `app/page/fake/fakeGateway.ts` (the fake gateway).
- `app/phone/call/CallProto.kt`, `app/phone/call/CallModel.kt`, `app/phone/see/FramePick.kt` (which Frame to send), `app/phone/see/ShareFlow.kt` and `app/phone/see/TapMath.kt` for the phone.

The stand-ins have no login and are not how the real ones are protected. The stub relay and the page listen on this computer only and run on made-up data. Do not put either one on a network.

About the page: the face is a simple code-drawn one. The real page uses 3D art with moods, which is not in this repo. The page here has the chat column, approval cards and tap replies only. Its other panels are not here, and neither are the loose-end cards. It uses a small stand-in stylesheet, so it looks close to the real page, not the same.

Left out on purpose, and why:

- Everything that decides who may connect to the relay and what she may see or do. That is the part that guards the house, and I do not describe how it works.
- The face blur, her prompts, the models, the list of voices, and a privacy filter for words about people. They are private, or they are not mine to share.
- The 3D art, sounds, icons and fonts, the mood camera, the pet, travel, and the page's goals, feed, connectors, activity and browser panels.
- A few Kotlin tests that need the Android toolkit or read my live files. Only the plain ones are here.

## What I would do now

Sign up for a ready-made assistant first. Build only if you want the learning, or you need something none of them offers. If you do build, start with a chatbot, add one action at a time, and put the rule about asking before acting in on day one, not later.

```mermaid
flowchart TD
    A[I want an AI assistant] --> B{Do I want to learn how it works, or just have the help?}
    B -->|Just the help| C[Sign up for a ready-made assistant]
    B -->|Learn| D{Does a ready-made one already do what I need?}
    D -->|Yes| C
    D -->|No| E[Build small: one action at a time, ask before acting]
    C --> F[Check the maker's own page for what it does today]
```

## Try it in five minutes

You need Node 22.18 or later, and Python 3.10 or later for the relay demos.

```
git clone https://github.com/wilsonhuynh1978-cmyk/demi-case-study.git
cd demi-case-study
npm install
npm test
npm run check
python app/relay/talk.py
pip install numpy wsproto
python app/relay/call_demo.py
npm run page
```

`npm install` needs the network once, for the page. `npm test` ends with `fail 0`. `npm run check` ends with `CLAIMS: OK`. `npm run table` prints the comparison table.
`python app/relay/talk.py` ends with `TALK: OK`, and `python app/relay/call_demo.py` ends with `CALL: OK`.
`npm run page` starts the page on this computer only and prints its address. Open that address.
Without numpy and wsproto, 6 of the 9 call-demo tests skip by name.

## Evidence it works

The tests start the claim checker as a child process on made-up data in a temporary folder. They never touch real files. They cover:

- good data and a matching README gives `CLAIMS: OK`
- a cell with no text, no source or no date fails
- an invalid date, a date in the future and a date more than 60 days old fail
- a source on the wrong site, a look-alike host and a plain `http:` source fail
- a README table out of step with the data fails, and so does a README with no table markers
- a missing data file, a missing README and data that is not JSON fail
- a home-built cell needs text but no source or date
- a failure line never shows cell text, links or stack traces
- more than five reasons are cut to five plus a count
- an unknown command fails with a usage line

The code has its own tests. They all use made-up data, and they never print a value that could be private.

- `app/relay/test/talk.test.mjs` runs `talk.py` as a child process: the built-in demo ends `TALK: OK`; a long answer comes out as separate sentences; "stop" cuts her off after the first sentence, and so does "Demi, stop please"; "can you stop" and "bus stop" do not; a different name list changes who the stop word is for; a settings file can let any line cut her off; a settings file that is not JSON falls back to the safe default; a half-said line joins the next one into one turn; made-up coordinates in a note come out as `[location]`; no input, an unknown option and a missing Python are clean failures.
- `app/relay/test/call_demo.test.mjs` runs `call_demo.py`: the call ends `CALL: OK`, she is cut off mid-answer and no old audio arrives after the cut, the stub relay refuses any host but this computer and any path but the call path, and nothing under `app/relay/stub/` carries a login header. Without numpy and wsproto, 6 of its 9 tests skip, and each says so by name.
- `app/page/fake/fakeGateway.test.ts` runs the fake gateway: a sent message appears, "typing" shows, a reply with tap replies arrives, a tap reply gets an answer, an approval can be allowed or denied, bad input is refused, stop clears the reply, and the state you read is a copy.
- `app/page/ui/demi-chips.test.mjs` runs the tap-reply parser on its own examples.
- `app/page/site/start.test.mjs` runs a copy of the page starter in an empty folder and checks that it says next is not installed and stops.

The Kotlin tests passed in a private run on my computer: 110 tests. They are read-along: this repo has no build file for them.

Every Claim in the table has its official page and the date I checked it. The check fails after 60 days on purpose, so an old table cannot pass as a current one.

## Words and shape

The words are in `GLOSSARY.md`: Chatbot, Agent, Harness, Ready-made assistant, Home-built assistant, Claim, Loose end, Call, Relay, Turn, Stub model, Stub relay, Fake gateway, Frame, Tap reply and Read-along code.

- `data/comparison.json` holds the table: one entry per product, with each Claim's text, source page and date checked, and the list of the maker's own sites.
- `bin/claims.mjs` is the front door. `node bin/claims.mjs check` ends with `CLAIMS: OK` or `CLAIMS: FAIL (<why>)`. `node bin/claims.mjs table` prints the table.
- `test/claims.test.mjs` holds the tests for the claim checker.
- `app/` holds the code, as mapped in "The app's code" above. A Call is one spoken conversation between the phone and the Relay, the program on the home computer that the phone calls. The stub relay and the stub model stand in for the real relay and the real model, and the fake gateway stands in for the page's back end.

## Limits and safety

- Facts are dated, and prices change. Check the maker's page for today's price.
- This is not a review, a test or a ranking of any product.
- Demi is described in general words on purpose.
- The app's code here is a part of the real code, cleaned before release. The stand-ins that run it have no login and are not how the real ones are protected.
- The Kotlin is read-along code. There is no build file, and I do not promise it builds on your machine.
- The checker proves a Claim has a source and a date. It cannot prove the maker's page says what the table says. Each page was opened and read on the date shown.

## What it does not reveal

Nothing private. No names of people, no real messages, no settings, and no description of how its safety controls work. The code from the assistant that is here was cleaned of private values, and the rest of it stays home.

## License and dependencies

This repo is MIT. Node 22.18 or later. The tests use Node's built-in test runner.

The direct npm dependencies are all under permissive licences:

| Package | Version | Licence |
|---|---|---|
| next | 16.2.7 | MIT |
| react | 19.2.4 | MIT |
| react-dom | 19.2.4 | MIT |
| lucide-react | 1.17.0 | ISC |
| typescript (dev) | 5.9.3 | Apache-2.0 |
| @types/react (dev) | 19.2.17 | MIT |
| @types/react-dom (dev) | 19.2.3 | MIT |
| @types/node (dev) | 20.19.42 | MIT |

`next` brings its own dependencies, under their own licences. Outside the usual permissive set (MIT, ISC, BSD, Apache-2.0), my install found `caniuse-lite` (CC-BY-4.0), `tslib` (0BSD), and optional image packages named `@img/sharp-...` (LGPL-3.0-or-later; npm installs only the one that matches your machine). None of them is copied into this repo.

The call demo needs two Python libraries: numpy (BSD-3-Clause) and wsproto (MIT). The Kotlin is read-along code with no build file. A private run of it needs JUnit 4 (EPL-1.0), org.json and kotlinx-coroutines, which are not part of this repo.

## Stands alone

Yes, after one `npm install`, which needs the network once. The code calls nothing outside this computer, and no file from anywhere else is needed. The page is started with the framework's usage reporting switched off, though the framework's development server may still ask the npm registry whether a newer version exists. The page and the stub relay listen on this computer only.
