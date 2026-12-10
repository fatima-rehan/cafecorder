# CafeCorder

A logbook for cafe visits, wherever you are. Log what you ordered, what you paid and how you'd rate it, mark work sessions (wifi, outlets, seating, noise), add a photo, and share your favourites on a public feed.

Visit @ https://cafecorder.vercel.app/

## Features

- **Your logbook:** add, edit and delete visits. Filter by neighbourhood and sort by newest or rating.
- **Work sessions:** mark a visit as a work session and note wifi, outlets, seating, laptop policy and noise level. These details show on shared posts too.
- **Stats:** total visits, unique cafes, total spent and average rating.
- **Extras:** add anything else you ordered, like a pastry on the side, each with its own price. Totals include them. The price is optional.
- **Notes:** add a note to any visit. It stays private unless you choose to share it on your post.
- **Photos:** upload a photo, then drag and zoom to frame it. It's cropped and resized in the browser before upload.
- **Explore:** a public feed of shared visits, a leaderboard of the top-rated cafes, and a map of shared cafes with your location.
- **Types:** tag a visit as Coffee, Matcha, Tea house or Yemeni (or several) and filter Explore and your own logbook by type.
- **Map:** add an address and the cafe gets pinned, on the public map and on your own map in My visits (private visits included, only you see those). Addresses are geocoded once with OpenStreetMap's Nominatim and the map uses Leaflet with OpenStreetMap tiles.
- **Likes and Want to go:** like shared posts and top cafes (everyone sees the like counts), and bookmark cafes to a Want to go list. Logging a visit from that list fills in the cafe for you.
- **Accounts:** sign up and log in. Every visit is private to its owner unless shared, and a shared visit can leave your name off.

## Tech stack

| Layer | Tech |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Web MVC, Spring Data JPA (Hibernate), Bean Validation |
| Auth | Spring Security, stateless JWT, BCrypt password hashing |
| Database | PostgreSQL (Supabase) |
| Frontend | React + Vite, plain JavaScript and CSS |
| Tests | JUnit 5, Mockito, MockMvc |

## How it's built

```
React frontend  --HTTPS + JWT-->  Spring Boot REST API  --JDBC-->  PostgreSQL

controller  ->  service  ->  repository
```

- Controllers handle HTTP and validation, services hold the logic, and repositories talk to the database.
- Regular visits and work sessions share one `cafe_visits` table using JPA single-table inheritance (`StudyCafe extends Cafe`).
- The schema is plain SQL in `schema.sql`. Queries use Spring Data, JPQL and native PostgreSQL for the leaderboard.
- Errors come back as consistent JSON (`ProblemDetail`) with per-field messages.

## API

| Method | Path | Description |
|---|---|---|
| POST | `/api/auth/register` | Create an account |
| POST | `/api/auth/login` | Log in, returns a token |
| GET | `/api/auth/me` | Current user |
| GET | `/api/visits` | My visits (`?neighbourhood=`, `?sort=RECENT\|RATING`) |
| GET | `/api/visits/{id}` | One visit |
| POST | `/api/visits` | Log a visit |
| PUT | `/api/visits/{id}` | Update a visit |
| DELETE | `/api/visits/{id}` | Delete a visit |
| GET | `/api/visits/stats` | My stats |
| GET | `/api/visits/ids` | Ids of my visits, so Explore keeps my own posts view only |
| GET | `/api/visits/{id}/reactions` | How many other people liked my visit and saved its cafe |
| GET | `/api/visits/neighbourhoods` | Neighbourhoods I've visited |
| GET | `/api/feed/photos` | Public feed (`?sort=RECENT\|TOP`) |
| GET | `/api/feed/visits/{id}` | One shared post with its like count |
| GET | `/api/feed/visits?ids=3,26` | All the shared posts behind one top cafe card |
| GET | `/api/feed/top-cafes` | Top cafes (`?sort=TOP\|RECENT`) |
| GET | `/api/feed/map` | Shared cafes with coordinates, for the map |
| GET | `/api/likes` | Ids of the posts I've liked |
| PUT | `/api/likes/{visitId}` | Like a shared post |
| DELETE | `/api/likes/{visitId}` | Unlike a post |
| GET | `/api/saved` | My Want to go list |
| POST | `/api/saved` | Save a cafe from a shared post (`{visitId}`) |
| DELETE | `/api/saved/{id}` | Remove a saved cafe |
| GET | `/api/photos/{key}` | An uploaded photo (`/thumb` for the smaller version), cached by browsers for a year |
| GET | `/api/health` | Returns `ok`, for uptime checks |

## Running locally

Backend (needs Java 21 and a PostgreSQL database):

```
cd backend
cp .env.example .env   # fill in your database details and a JWT secret
./mvnw spring-boot:run
```

Frontend:

```
cd frontend
cp .env.example .env
npm install
npm run dev
```

Tests: `cd backend && ./mvnw test` (no database needed).
