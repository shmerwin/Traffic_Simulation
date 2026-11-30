netconvert --node-files intersection.nod.xml --edge-files intersection.edg.xml --output-file intersection.net.xml --no-turnarounds true --tls.default-type static
python generate_routes.py
