# Task project

A long-running worker calls `app.core/label`. A fresh JVM reads
`src/app/core.clj`; the running session already has the old var.
