# Synthetic configuration for checks and the isolated offline fixture. Never connected to a real Firebase project.
import json
import sys
package, output = sys.argv[1:]
def client(name):
    return {"client_info":{"mobilesdk_app_id":"1:000000000000:android:0000000000000000000000","android_client_info":{"package_name":name}},"oauth_client":[],"api_key":[{"current_key":"compile-only-not-a-real-api-key"}],"services":{}}
with open(output, "w") as f:
    json.dump({"project_info":{"project_number":"000000000000","project_id":"ci-compile-only","storage_bucket":"ci-compile-only.invalid"},"client":[client(n) for n in (package, package+".beta", package+".web", package+".offline", "org.telegram.messenger", "org.telegram.messenger.web")],"configuration_version":"1"}, f)
