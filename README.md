# Working Shop API

Минимальный рабочий Ktor backend с регистрацией, логином, товарами, заказами, статистикой и Docker.

## Быстрый запуск

```bash
docker compose up --build
```

Сервис поднимется на `http://localhost:8080`.

Swagger UI:

```text
http://localhost:8080/openapi
```

## Дефолтный админ

- email: `admin@example.com`
- password: `admin123`

## Основные маршруты

- `POST /auth/register`
- `POST /auth/login`
- `GET /products`
- `GET /products/{id}`
- `POST /products` admin
- `PUT /products/{id}` admin
- `DELETE /products/{id}` admin
- `POST /orders`
- `GET /orders`
- `DELETE /orders/{id}`
- `GET /stats/orders` admin
