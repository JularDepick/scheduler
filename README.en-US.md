<div align="center">

# scheduler

[![Version](https://img.shields.io/badge/Version-0.1.0-green)](https://github.com/JularDepick/scheduler/tree/main)
[![Copyright](https://img.shields.io/badge/Copyright-JularDepick-0066AA)](./COPYRIGHT)
[![License](https://img.shields.io/badge/License-Apache--2.0-yellow)](./LICENSE)

[简体中文](./README.md) |
**[English]**

</div>

An offline Android app that combines a class timetable, a personal schedule, and to-dos.

---

## Features

- Today: a home tab that aggregates today's classes and schedule, highlights the current or next class in a warm orange hero card, and lists classes and events on a unified timeline with course details on tap.
- Timetable: a weekly grid view; each course carries weekday, section range, week range with odd or even week filters, and its own color. Any class can be cancelled or rescheduled for a specific date, and the adjustment applies to both the timetable and Today.
- Agenda: a week strip with schedule and to-do items grouped by date, supporting all-day and timed entries, completion marks, and an undone-only filter.
- Course management: search, filter by weekday or color, sort by name or teacher, duplicate courses and sessions, and delete courses and sessions.
- Multiple timetables: create, duplicate, switch, and delete timetables for different semesters.
- Text sharing and passphrases: generate a text summary or an offline compressed passphrase for the current or all timetables and share it via the system sheet; paste a passphrase to preview and import it.
- Class reminders: local notifications 5, 10, 15, or 30 minutes before class; tapping a notification opens the matching class.
- Import and export: private JSON and ICS calendar import/export, WakeUp backup import, and CSV template import, with merge, overwrite, and replace strategies.
- Home widgets: today's classes, next class, and week overview widgets that adapt to their size and open the matching class or week on tap.
- Settings: secondary pages for timetables, term and section times, appearance, reminders, data and backup, and about; the warm orange brand theme is used by default with dynamic color turned off.
- Local storage: data is kept in app-private storage, with no account and no network required; see [Privacy](./PRIVACY.md) for system backup behavior.

---

## Copyright

Copyright &copy; 2026 JularDepick

See [COPYRIGHT](./COPYRIGHT).


## License

This repository is licensed under the [Apache-2.0 License](./LICENSE).

## Contributing

Build and test instructions are in [CONTRIBUTING.md](./CONTRIBUTING.md); vulnerability reporting is in [SECURITY.md](./SECURITY.md).
