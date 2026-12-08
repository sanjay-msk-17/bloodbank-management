# LifeDrop: Blood Bank Management

Mini project for **Web Application Development**.

| Layer | Technology |
|---|---|
| Front end | HTML5, CSS3, JavaScript |
| Back end | Java (JDK built-in `HttpServer`, no framework) |
| Database | MySQL |
| Connectivity | JDBC (MySQL Connector/J) |

## Project structure

```
blood-bank-management/
├── .vscode/
│   └── settings.json           VS Code Java settings
├── database/
│   └── schema.sql              tables + sample data (run once)
├── lib/
│   └── mysql-connector-j-x.x.x.jar    <- you add this (JDBC driver)
├── src/bloodbank/              JAVA BACK END
│   ├── Main.java               web server + REST API routes
│   ├── DBConnection.java       JDBC connection (reads db.properties)
│   ├── AdminDAO.java           login query
│   ├── DonorDAO.java           donors: list / add / delete
│   ├── InventoryDAO.java       stock, dashboard numbers, donations
│   ├── RequestDAO.java         requests: list / add / approve / reject
│   ├── Json.java               ResultSet -> JSON helper
│   └── HttpError.java          error with an HTTP status code
└── web/                        FRONT END
    ├── login.html
    ├── index.html              dashboard, donors, donations, requests
    ├── css/style.css
    └── js/app.js
```

## What you need installed

1. **JDK 17 or newer** (JDK 21 is fine)
2. **MySQL Server** (with MySQL Workbench or the command line)
3. **VS Code** with the **Extension Pack for Java**
4. **MySQL Connector/J** `.jar` file, placed in `lib/`

No Tomcat, Maven or Spring is needed.

## Run it

1. **Create the database.** In a terminal from the project folder:
   ```
   mysql -u root -p < database/schema.sql
   ```
   (or open `database/schema.sql` in MySQL Workbench and run it).
2. **Set your DB credentials.** Copy `db.properties.example` to `db.properties` and fill in your MySQL user and password (this file is git-ignored).
3. **Add the driver.** Copy `mysql-connector-j-x.x.x.jar` into `lib/`.
4. **Start the server.** Open `src/bloodbank/Main.java` in VS Code and click **Run** above `main`.
   You should see `Connected to MySQL.` and `Blood Bank is running...`.
5. **Open** <http://localhost:8080> and sign in with **admin / admin123**.

### Run from the terminal instead

Windows:
```
javac -cp "lib/*" -d out src/bloodbank/*.java
java -cp "out;lib/*" bloodbank.Main
```
macOS / Linux:
```
javac -cp "lib/*" -d out src/bloodbank/*.java
java -cp "out:lib/*" bloodbank.Main
```
Always run from the project root so the server can find the `web` folder.

## Features

- Staff login (password stored as a SHA-256 hash in MySQL)
- Dashboard with live blood stock for all 8 groups, plus low-stock warnings
- Donor registration, search, blood-group filter and delete
- Donation entry that raises stock and enforces a 90-day gap between donations
- Blood requests with urgency; approving one deducts stock and refuses if stock is too low
- Stock changes use JDBC **transactions** so stock and records never go out of step

## API summary

| Method | URL | Purpose |
|---|---|---|
| POST | `/api/login` | sign in, returns a token |
| GET | `/api/stats`, `/api/stock` | dashboard numbers, units per group |
| GET / POST / DELETE | `/api/donors` | list, register, delete donors |
| GET / POST | `/api/donations` | list, record donations |
| GET / POST | `/api/requests` | list, create requests |
| POST | `/api/requests/approve`, `/api/requests/reject` | process a request |
