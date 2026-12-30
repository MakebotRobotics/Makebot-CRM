# Phase 10: Excel / CSV import and export

Keep your existing database and sign-in environment settings. In the backend Windows Command Prompt:

```cmd
cd /d C:\makebot-crm
docker compose up -d postgres
cd backend
C:\apache-maven\apache-maven-3.10.3\bin\mvn.cmd spring-boot:run
```

In a second Windows Command Prompt:

```cmd
cd /d C:\makebot-crm\frontend
npm start -- --port 4200
```

Sign in as Staff or Admin and open [Import / Export](http://localhost:4200/import-export).

## Manual test with disposable records

1. Save this as **UTF-8** in Notepad named `test-students.csv`:

   ```csv
   First Name,Last Name,Email,DOB,School,School City
   Riya,Shah,phase10.riya@example.com,12/06/2013,Phase 10 Greenwood,Mumbai
   Riya,Duplicate,phase10.riya@example.com,2013-06-12,Phase 10 Greenwood,Mumbai
   Asha,Shah,not-an-email,2014-03-10,,
   ```

2. Upload the file, choose **Students**, and review the suggested mapping. Leave **Create missing schools or centres** unchecked. Validate. Expect one warning, one duplicate, and one error.
3. Confirm the import. Expect one Student created, one duplicate skipped, and one error. Download the error report and check its **Reason** column.
4. Repeat with a new email address and **Create missing schools or centres** checked. Expect the new Student linked to **Phase 10 Greenwood**, which was created if it didn't already exist.
5. In Directory → Students, search for **phase10**, select a row, and click **Export to Excel**. Try **Select all matching** and uncheck one record to check that exclusions carry through.
6. In Import / Export, try an all-records export, a filtered export, and a template. Open the template's example date in Excel to confirm it is a date cell.
7. Sign in as Viewer. The Import / Export entry and the Directory export button should not be available.

Downloads are .xlsx files. Import uses the first worksheet. When entering multiple mentor school or centre names in one cell, separate them with semicolons and use the same order for the optional cities. A student can have at most one school. Imports never overwrite existing records.

You can download a starter workbook before selecting a file: choose **Template record type**, then click **Download import template**. Each template has one header row and one example row.

For Excel sheets with a title above the column names, set **Header row** to the row that contains the actual column names. For the Didac leads workbook, that is row **2**. The importer still rejects a populated cell if its column has no header.

No existing migrations need editing. Flyway applies the new V8 migration when the updated backend next starts; don't reset the database.
