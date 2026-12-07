-- Project bundles use the existing private project-assets bucket and per-account storage quota.
update storage.buckets
set allowed_mime_types = array_append(allowed_mime_types, 'application/zip')
where id='project-assets' and not ('application/zip'=any(allowed_mime_types));
