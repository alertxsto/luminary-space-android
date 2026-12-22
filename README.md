# Luminary Space

Luminary Space is an Android app for studying from your own material. You create a course, upload lecture PDFs, write notes, drill flashcards, take quizzes and mock exams, and ask a built-in chat agent questions that it answers from the pages you uploaded. Each user's data is stored in Firebase.

It is written in Java with Material 3. The interface is in Indonesian; the English meaning of the labels is listed at the end.

This is a final project for Mobile App Development, M-IT Class 2, 2025, President University.

Authors:

- Indriyani Putri Dwi Irianto (001202500171)
- Dwiky Candra (001202500082)
- Thalita Humility Everest Silalahi (001202500227)

## Features

### Registration, sign-in and Home

Sign-in is its own activity, `AuthActivity`, which is the launcher. The registration form has a username (text input), a password (password input with show/hide), the study programme (Spinner), the daily study target (SeekBar, 15 to 240 minutes in steps of 15), a consent CheckBox that must be ticked, and the Daftar button. Wrong credentials or a missing checkbox show an error inside the form.

After a successful sign-in, `AuthActivity` starts `MainActivity` with an explicit Intent. For a new account the Intent carries the programme and target as extras, and `MainActivity` saves them to the user's preferences. Settings shows and edits both values, and Home compares today's study time with the target. Signing out starts `AuthActivity` again and clears the task.

![Sign-in, registration form, spinner and validation](screenshots/login.jpg)

Home shows what to do next and why, the study streak, the number of due flashcards and a focus timer (15, 25 or 45 minutes).

![Home and focus timer](screenshots/home.jpg)

The "next focus" card picks, in this order: a deadline due within two days (or overdue by up to seven), a task from today's study plan, due flashcards, the next topic of the course roadmap.

### Courses and course summary

A course has a name, code, semester, lecturer, credits, a syllabus text and a colour. Opening it shows six tabs: Summary, Materials, Agent, Notes, Practice and Lab. The Summary tab holds the topic map, deadlines, class schedule, grades and a study plan that can be generated from the nearest deadline.

![Courses](screenshots/courses.jpg)

### Materials and PDF reader

Upload PDF, Markdown or text files, or download one from a URL. The text of every page is extracted with PdfBox and stored, so the pages can be searched and read by the agent. The reader supports page navigation, zoom and bookmarks.

![Materials and reader](screenshots/materials.jpg)

### Search and cheat sheet

Search finds PDF pages, material titles, notes, flashcards and topics, with a snippet for each hit. Pages are ranked by how many different query words they contain, then by how often. The cheat sheet collects definitions (`**term**: meaning`) and formulas (`$$...$$`) from the notes of a course.

![Search, version history and cheat sheet](screenshots/search.jpg)

### Notes

Markdown editor with a formatting bar and a preview that renders LaTeX. `[[Title]]` links to another note, and the target lists the notes that mention it. Earlier versions of a note can be restored.

![Notes](screenshots/notes.jpg)

### Flashcards

Decks with spaced repetition. After each card you rate it (Lupa, Sulit, Bisa, Mudah) and the buttons show when it will come back. Cloze cards use `{{c1::answer}}`. Cram mode goes through all cards without changing the schedule. Cards can be imported and exported as CSV.

![Flashcard session](screenshots/flashcards.jpg)

The schedule is computed in `Study.schedule`:

| Rating | Next interval | Ease |
| --- | --- | --- |
| Lupa (again) | about 14 minutes | -0.2, minimum 1.3 |
| Sulit (hard) | previous x 1.2, at least 1 day | -0.1, minimum 1.3 |
| Bisa (good) | 1 day, then 4 days, then previous x ease | unchanged |
| Mudah (easy) | as good, x 1.3 | +0.15, maximum 3 |

### Quiz and exam

Quizzes show one multiple-choice question at a time, mark the answer and show the explanation. The exam simulation combines quizzes with essay questions taken from the flashcards. Essays are graded offline by keyword coverage (85 %) and answer length (15 %), which is a rough check of words, not of meaning. The result page lists what to repeat.

![Quiz](screenshots/quiz.jpg)
![Exam](screenshots/exam.jpg)

### Review and code lab

The Review tab collects the due flashcards of all courses. The Lab tab runs JavaScript (Rhino, with a class shutter and an instruction limit) or SQL (a temporary in-memory SQLite database).

![Review and lab](screenshots/review-lab.jpg)

### Study Agent

A streaming chat that works from the course material. It can list and search the PDFs, read pages, search open-access papers (OpenAlex and arXiv), download a document into the library, and show quizzes, flashcards, choice buttons and other widgets in the chat. It has three modes: Tutor, Kelas (short answers) and Tugas (guides instead of giving the answer). Provider errors, such as no balance, are shown as a card with a retry button.

![Study Agent](screenshots/agent.jpg)

Four API types are supported: OpenAI Chat, OpenAI Responses, Anthropic and Gemini. Built-in providers are Anthropic, Google Gemini, OpenAI and OpenRouter, and any compatible service can be added in Settings. The agent has 24 tools, defined in `app/src/main/assets/agent_tools.json`.

### Settings and dark mode

Account (username, study programme, daily target), theme (system, light, dark), dynamic colour, default provider and thinking level, backup export and import, calendar export. The app follows the system dark mode and switches immediately.

![Settings](screenshots/settings.jpg)
![Dark mode](screenshots/dark-mode.jpg)

## Project requirements

- Intent and Activity: `AuthActivity` starts `MainActivity` with an explicit Intent and extras, sign-out starts `AuthActivity` again, and implicit Intents open links and files.
- Form: the registration form has a text input, a password input, a Spinner, a CheckBox, a SeekBar and a Button.
- Database: Firebase Authentication and Cloud Firestore, with a local SQLite fallback.
- Workflow and design: Material 3, bottom navigation, light and dark themes.

## Tech stack

- Java 11, Android SDK (minSdk 24, target and compile 37), Gradle
- Material Components 1.12 (Material 3). The screens are built in code with the helper class `Ui`; the only XML layout is the shell with the bottom navigation.
- Firebase Authentication (Email/Password) and Cloud Firestore
- OkHttp (network and streaming), PdfBox-Android (PDF text), Markwon (Markdown and LaTeX), Rhino (JavaScript)

## Project structure

```
app/src/main/
  assets/                agent_prompt.txt, agent_tools.json
  res/                   layout (shell), values and values-night, drawable, xml
  java/com/example/luminaryspace/
    App.java
    data/                Db, J, Blobs
    study/               Study, Pdf, CodeRunner, Formula
    ai/                  Agent, Llm, Providers, Tools, WebSearch, Net
    ui/                  AuthActivity, MainActivity, Ui, Md, Cloze and the screen and pane classes
firestore.rules
storage.rules
```

- `ui` depends on `study`, `ai` and `data`; `study` and `ai` depend on `data`.
- There are two activities. `AuthActivity` handles sign-in and registration. `MainActivity` hosts everything else: it keeps a stack of `Screen` objects, and the bottom bar switches between four root screens.
- `Db` keeps every collection in memory and updates it from Firestore snapshot listeners, so screens read from memory and stay in sync with the server.

## Data model

Every record is one JSON document stored as `users/{uid}/{collection}/{id}` with a single field `j` that holds the JSON text. There are 21 collections: courses, materials, page_chunks, roadmap_items, deadlines, bookmarks, notes, note_versions, flashcard_decks, flashcards, quiz_sets, quiz_attempts, study_sessions, session_messages, session_attachments, study_plan_tasks, course_schedules, grade_components, study_time_logs, ai_providers and prefs.

Usernames are mapped to `name@luminary.local` for Firebase Email/Password sign-in. Without `google-services.json` the app stores the same documents in a local SQLite table instead, so it still runs.

## Build and run

1. Install Android Studio with the Android SDK for API 37.
2. In the Firebase console, create a project and add an Android app with the package name `com.example.luminaryspace`.
3. Download `google-services.json` and copy it to `app/`. The file is not in this repository.
4. Enable Authentication with the Email/Password provider and create a Cloud Firestore database.
5. Publish the rules from `firestore.rules`:

   ```
   match /users/{uid}/{document=**} {
     allow read, write: if request.auth != null && request.auth.uid == uid;
   }
   ```

6. Open the project in Android Studio and run it, or build from a terminal:

   ```
   ./gradlew :app:assembleDebug
   ```

   The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
7. For the agent, open Settings and enter an API key for a built-in provider, or add your own provider.

## Testing

The app was tested by hand on an Android emulator (API 37): registration form (Spinner, SeekBar, required checkbox), the move from `AuthActivity` to `MainActivity`, sign-out and sign-in with data restored from Firestore, PDF upload and reading, search, notes, flashcards (cloze, CSV import and export, cram mode), quiz, exam, the code lab, dark mode and the agent. Android lint reports no errors.

Not tested: backup export and import, calendar export, the deadline, schedule and grade forms, the automatic study plan, interactive widgets created by the agent, image attachments, API types other than OpenAI-compatible, release builds, physical devices and tablets. There are no automated tests besides the template examples.

## Known limitations

- API keys entered in Settings are stored in the user's own Firestore document. The security rules protect them, but a production app should keep keys on a server.
- The network security configuration allows cleartext traffic so a provider on the local network can be used.
- Usernames are mapped to a fictional e-mail address, so there is no password reset.
- Essay grading compares words and does not understand meaning.
- The interface is Indonesian only.
- The agent needs a provider with credit; the rest of the app works without one.

## Interface labels

Beranda = Home, Matkul = Courses, Setelan = Settings, Materi = Materials, Catatan = Notes, Latihan = Practice, Ringkasan = Summary, Kuis = Quiz, Ujian = Exam, Belajar = Study, Mode kebut = Cram mode, Lupa / Sulit / Bisa / Mudah = Forgot / Hard / Good / Easy, Tampilkan jawaban = Show answer, Coba lagi = Try again, Lembar contekan = Cheat sheet, Timer fokus = Focus timer.
