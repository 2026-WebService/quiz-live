# Course reads

C2 returns courses owned by the professor or joined by the student. C3 requires course membership. C5 requires the course professor and returns student ID, name, and join time. Missing courses return 404; forbidden access returns 403. Lists have stable chronological order.

Use existing Spring Boot entities and membership checks. Keep the React mock preview architecture, add matching mock reads and a course detail screen, and retain question management. Backend only would leave the features inaccessible in the preview; replacing the entire preview with authenticated HTTP is outside this work.
