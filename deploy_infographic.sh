#!/bin/bash  

targetName=m3sport-patient-infographic-engine
serverDomain=m3sport.biit-solutions.com

echo ""
echo "Script to deploy the infographic engine at $serverDomain"
echo ""

echo ""
echo "########--M3SportPatientInfographicEngine--########"
mvn clean install

#It had a '-' in the end (target/${targetName}-*) but removed since the version is not added when the jar is created
set -- target/${targetName}*
engineName=$(basename `echo "$1"`)
echo "found ${engineName}"

echo "Delete any previous copy in $serverDomain:/tmp"
ssh $serverDomain rm -rf /tmp/${targetName}*
echo "Copy $engineName to $serverDomain:/tmp"
scp target/$engineName $serverDomain:/tmp

cd ..


ssh $serverDomain << ENDSSH
echo ""
echo "Connected via ssh to $serverDomain"
echo ""
echo "Delete old .jar: ${targetName} from the runing container"
docker exec usmo /bin/sh -c "rm -rf /infographics-plugins/${targetName}*;exit;cmdn"
echo ""
echo "Copy from /tmp folder to the plugins folder"
docker cp /tmp/${engineName} usmo:/infographics-plugins
rm /tmp/${engineName};
echo ""
echo "Restart usmo and the rproxy:"
docker restart usmo && docker restart rproxy
echo ""
echo "########--Disconect from $serverDomain--########"
exit
ENDSSH
  

echo ""
echo "########--Done--########"