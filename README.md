# 🎬 CinePass – Cinema Ticket Booking System

## 📌 Project Overview

CinePass is a microservices-based Cinema Ticket Booking System developed using **Java Spring Boot and Service-Oriented Architecture (SOA)**.

The application allows users to register, log in, explore movies, view available shows, select seats and book cinema tickets. It uses independent microservices to improve modularity, scalability, maintainability and reliability.

## 🎯 Project Objectives

- Develop a cinema ticket booking application using microservices architecture.
- Implement communication between services using REST APIs.
- Provide secure authentication using JWT.
- Manage movies, shows, users and bookings.
- Prevent double booking through seat allocation and locking.
- Integrate PostgreSQL for persistent data storage.

## 🏗️ System Architecture

CinePass follows a microservices architecture consisting of independent services.

### Microservices

| Service | Responsibility |
|---|---|
| Eureka Server | Service registration and discovery |
| API Gateway | Central entry point and request routing |
| User Service | User registration, login and authentication |
| Movie Service | Movie details and movie management |
| Show Service | Show management and seat availability |
| Booking Service | Ticket booking and seat allocation |

### Architecture Flow

Client → API Gateway → Microservices → PostgreSQL

Eureka Server manages service registration and discovery.

## 🛠️ Technologies Used

| Technology | Purpose |
|---|---|
| Java 21 | Programming language |
| Spring Boot | Backend development |
| Spring Cloud | Microservices development |
| Netflix Eureka | Service discovery |
| Spring Cloud Gateway | API routing |
| Spring Security | Application security |
| JWT | Authentication |
| BCrypt | Password hashing |
| Spring Data JPA | Database operations |
| PostgreSQL | Database management |
| Maven | Dependency management |
| Git & GitHub | Version control |

## ✨ Key Features

### 1. User Management
- User registration and login.
- Secure password hashing using BCrypt.
- JWT-based authentication.
- Role-based authorization.

### 2. Movie Management
- Add new movies.
- View available movies.
- Update movie information.
- Delete movie records.

### 3. Show Management
- Manage movie shows.
- Display show information.
- Track seat availability.

### 4. Ticket Booking
- Select movies and shows.
- Choose available seats.
- Lock selected seats for 10 minutes.
- Confirm bookings.
- Automatically release seats when the booking lock expires.

### 5. Security
- JWT token generation and validation.
- Protected API endpoints.
- Role-based access control.
- Secure password storage.

## 🔄 Booking Workflow

1. User registers or logs into the application.
2. User receives a JWT authentication token.
3. User views available movies.
4. User selects a movie and show.
5. User selects an available seat.
6. The selected seat is locked for 10 minutes.
7. Booking is confirmed.
8. If booking is not completed within the lock period, the seat becomes available again.

## 🔐 Security Implementation

CinePass uses Spring Security and JWT for secure access.

- BCrypt is used for password hashing.
- JWT is used to authenticate users.
- Protected endpoints require valid authentication.
- Role-based authorization restricts access to specific operations.

## 🗄️ Database Integration

PostgreSQL is used for storing application data.

Spring Data JPA is used for database connectivity and CRUD operations.

Main database operations:
- Create records.
- Read records.
- Update records.
- Delete records.

## 🔗 REST API Development

The application uses RESTful APIs for communication between microservices.

| HTTP Method | Operation |
|---|---|
| GET | Retrieve information |
| POST | Create new records |
| PUT | Update existing records |
| DELETE | Delete records |

Postman is used for API testing and validation.

## 🚀 How to Run the Project

### Prerequisites

- Java 21
- Maven
- PostgreSQL
- Eclipse IDE / IntelliJ IDEA
- Postman

### Steps

1. Clone the repository:

   ```bash
   git clone <your-github-repository-url>
   ```

2. Open the project in your IDE.

3. Configure PostgreSQL database credentials in the respective `application.properties` files.

4. Start the Eureka Server.

5. Start the individual microservices.

6. Start the API Gateway.

7. Verify service registration through the Eureka Dashboard.

8. Test the REST APIs using Postman.

## 🧪 Testing

The application can be tested using Postman.

Testing includes:
- User registration and login.
- JWT authentication.
- Movie CRUD operations.
- Show management.
- Seat availability.
- Ticket booking.
- API response validation.

## 📌 Future Enhancements

- Online payment gateway integration.
- Email and SMS booking notifications.
- QR-code-based ticket generation.
- Improved analytics and reporting.
- Enhanced booking experience.

## 🎓 Academic Project

**Project Name:** CinePass – Cinema Ticket Booking System

**Course:** SOA Programming

**Course Code:** 24SDCS03A

**Academic Year:** 2026–2027

---

⭐ Developed as an academic project using Java Spring Boot and Microservices Architecture.