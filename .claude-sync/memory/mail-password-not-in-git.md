---
name: mail-password-not-in-git
description: SMTP and mailbox passwords for voice.lab@mail.ru must never reach git; sync-claude.ps1 now redacts them from the chat copy automatically
metadata:
  node_type: memory
  type: project
  originSessionId: 7dd7eed9-af19-4a6a-9faa-d1fb53d9e9a3
  modified: 2026-10-28T15:20:19.425Z
---

On 28.10.2026 the user pasted the Mail.ru app password (and, unnecessarily, the mailbox password) into the chat. The app password lives only in `C:\dev\tomcat9\conf\voicelab-mail.properties` (deploy_clean.mjs copies it to the demo Tomcat); `voicelab-mail.properties` is in .gitignore.

Since 29.10.2026 `sync-claude.ps1` replaces secrets with «[скрыто]» before gzipping the transcript into `.claude-sync/`: `mail.password` from the Tomcat conf files plus every line of the local, gitignored `.claude-redact.txt` (holds the mailbox password and the 8-char prefixes that appeared in grep commands).

**Why:** `.claude-sync/` is committed, so the chat transcript would otherwise carry the passwords into the (private) GitHub repo.

**How to apply:** after sync-claude.ps1 and before committing, decompress the `.claude-sync/sessions/*.gz.part*` and confirm neither password (nor its first 6 chars) appears. When grepping for a secret, never type a long prefix of it into a command — that prefix lands in the transcript too; add any new secret to `.claude-redact.txt`. Never write either password into project files. Related: [[voicelab-restored-from-reports]].
