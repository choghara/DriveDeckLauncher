import express from "express";
import { createAssistantRouter } from "./service.js";

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "256kb" }));
app.use("/api", createAssistantRouter());

app.use((error, _request, response, _next) => {
  console.error(error);
  response.status(error.statusCode || 500).json({
    error: error.statusCode ? error.message : "The assistant service encountered an error."
  });
});

const port = Number(process.env.PORT || 8080);
app.listen(port, "0.0.0.0", () => {
  console.log(`DriveDeck repository assistant listening on port ${port}`);
});
