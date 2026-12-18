# File Service

## 1. Overview

The File Service manages media uploads, metadata lookup, and deletion. It persists file metadata in MongoDB, stores media through Cloudinary, and publishes upload and deletion notifications to Kafka.

## 2. Configuration / Environment Variables

| Variable | Default / Example | Purpose |
|---|---|---|
| `server.port` (property) | `8084` | HTTP server port. |
| `server.servlet.context-path` (property) | `/file` | Prefix for REST endpoint paths. |
| `spring.servlet.multipart.max-file-size` (property) | `50MB` | Maximum size of an individual uploaded file. |
| `spring.servlet.multipart.max-request-size` (property) | `200MB` | Maximum size of a multipart request. |
| `MONGO_URI_FILE_SERVICE` | Configured YAML default (URI credentials omitted). | MongoDB connection URI for file metadata. |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9094` | Kafka broker address. |
| `FILE_STORAGE_DIR` | `/app/uploads` | Configured file storage directory. |
| `DOWNLOAD_PREFIX` | `http://localhost:8888/api/v1/file/media/download/` | Configured download URL prefix. |
| `CLOUDINARY_CLOUD_NAME` | Configured YAML default. | Cloudinary account name. |
| `CLOUDINARY_API_KEY` | Configured value omitted. | Cloudinary API credential; supply through a secure environment. |
| `CLOUDINARY_API_SECRET` | Configured value omitted. | Cloudinary API secret; supply through a secure environment. |
| `CLOUDINARY_FOLDER` | `social-media` | Cloudinary root folder for stored media. |
| `JWT_SERVICE_KEY` | Required; no default. | JWT service key configuration. |

## 3. API Endpoints / Events

REST paths below include the configured `/file` context path.

| Method | Path | Description |
|---|---|---|
| `POST` | `/file/media/upload/{fileOwnerType}` | Uploads multipart files using the `files` form field; accepts optional `referenceId` and returns file records. |
| `DELETE` | `/file/media/{fileId}` | Deletes a file record by ID and returns a success message. |
| `GET` | `/file/media/{referenceId}` | Returns files associated with a reference ID; accepts optional `type` (`FileOwnerType`). |
| `GET` | `/file/media/profile/{ownerId}` | Returns profile media for the owner. |

| Direction | Topic / Event | Payload / Purpose |
|---|---|---|
| Published | `file-uploaded-topic` | String containing `fileId,ownerId` after a successful upload. |
| Published | `file-deleted-topic` | File ID string after a file record is deleted. |

## 4. Local Run & Test

Run these commands from the repository root:

```bash
./mvnw spring-boot:run -pl file-service
./mvnw test -pl file-service -am
```

## 5. Notes

- Multipart uploads are limited to `50MB` per file and `200MB` per request.
- The upload flow uses the authenticated principal name as the file owner ID.
- If Cloudinary deletion fails, the service logs the failure but continues deleting the MongoDB record and publishing the deletion event.
- Cloudinary API credentials are intentionally not reproduced here; configure credentials securely rather than relying on values embedded in configuration.
