sudo -u postgres psql -d projeto -c "TRUNCATE TABLE public.secure_documents, public.nodes RESTART IDENTITY CASCADE;"

