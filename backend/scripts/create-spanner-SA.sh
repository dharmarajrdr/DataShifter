PROJECT_ID=dharma-learn-gcp
SA=datashifter-spanner-sa

# 1. Create a service account
gcloud iam service-accounts create $SA \
  --display-name="DataShifter Spanner SA" \
  --project=$PROJECT_ID

# 2. Grant Spanner database access
gcloud projects add-iam-policy-binding $PROJECT_ID \
  --member="serviceAccount:$SA@$PROJECT_ID.iam.gserviceaccount.com" \
  --role="roles/spanner.databaseUser"

# 3. Download the JSON key
gcloud iam service-accounts keys create ~/spanner-sa-key.json \
  --iam-account=$SA@$PROJECT_ID.iam.gserviceaccount.com \
  --project=$PROJECT_ID
